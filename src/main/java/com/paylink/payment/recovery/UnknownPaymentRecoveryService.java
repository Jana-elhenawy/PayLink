package com.paylink.payment.recovery;

import com.paylink.payment.commission.service.AgentCommissionService;
import com.paylink.payment.event.PaymentLifecycleEventPublisher;
import com.paylink.payment.exception.PaymentNotFoundException;
import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.model.RecoveryBackoffPolicy;
import com.paylink.payment.port.BillerPort;
import com.paylink.payment.port.BillerStatusQuery;
import com.paylink.payment.port.BillerStatusResult;
import com.paylink.payment.port.WalletPort;
import com.paylink.payment.refund.RefundService;
import com.paylink.payment.repository.PaymentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resolves payments whose biller outcome was reported as {@code UNKNOWN}.
 *
 * <p>A biller confirmation captures the existing hold and completes the payment (including the
 * agent commission when applicable). A definitive refusal fails the payment and releases the hold
 * through {@link RefundService}. Any other answer (including a transport error) is treated as
 * inconclusive: the retry counter advances and the next check is scheduled. An {@code UNKNOWN}
 * payment is <strong>never</strong> refunded automatically, even after the retry budget is
 * exhausted.
 */
@Service
public class UnknownPaymentRecoveryService {

  private static final Logger log = LoggerFactory.getLogger(UnknownPaymentRecoveryService.class);

  private static final String REFUSED_REASON_CODE = "BILLER_REFUSED_ON_RETRY";
  private static final String REFUSED_MESSAGE = "Biller definitively refused the payment on retry.";
  private static final String REFUSAL_REFUND_REASON = "BILLER_REFUSED_ON_RETRY";

  private final PaymentRepository paymentRepository;
  private final BillerPort billerPort;
  private final WalletPort walletPort;
  private final AgentCommissionService agentCommissionService;
  private final RefundService refundService;
  private final PaymentLifecycleEventPublisher eventPublisher;
  private final RecoveryBackoffPolicy backoffPolicy;
  private final Clock clock;

  public UnknownPaymentRecoveryService(
      PaymentRepository paymentRepository,
      BillerPort billerPort,
      WalletPort walletPort,
      AgentCommissionService agentCommissionService,
      RefundService refundService,
      PaymentLifecycleEventPublisher eventPublisher,
      RecoveryBackoffPolicy backoffPolicy,
      Clock clock) {
    this.paymentRepository = paymentRepository;
    this.billerPort = billerPort;
    this.walletPort = walletPort;
    this.agentCommissionService = agentCommissionService;
    this.refundService = refundService;
    this.eventPublisher = eventPublisher;
    this.backoffPolicy = backoffPolicy;
    this.clock = clock;
  }

  /** Runs at most one recovery attempt for the supplied payment. */
  @Transactional
  public RecoveryOutcome recoverPayment(Integer paymentId) {
    Instant now = Instant.now(clock);
    Payment payment =
        paymentRepository
            .findById(paymentId)
            .orElseThrow(() -> new PaymentNotFoundException(String.valueOf(paymentId)));

    if (payment.getStatus() != PaymentStatus.UNKNOWN || payment.isReconciliationRequired()) {
      return RecoveryOutcome.SKIPPED;
    }
    Instant nextRetryAt = payment.getNextRetryAt();
    if (nextRetryAt == null || nextRetryAt.isAfter(now)) {
      return RecoveryOutcome.SKIPPED;
    }

    BillerStatusResult response = inquireStatus(payment);
    return switch (response.outcome()) {
      case CONFIRMED -> confirm(payment, response);
      case REFUSED -> refuse(payment, response);
      case ACCEPTED, UNKNOWN -> scheduleNextAttempt(payment, now);
    };
  }

  private BillerStatusResult inquireStatus(Payment payment) {
    try {
      BillerStatusQuery query =
          new BillerStatusQuery(
              payment.getReference(),
              payment.getBillerCode(),
              payment.getServiceCode(),
              payment.getAccountIdentifier(),
              payment.getBillerTransactionReference());
      BillerStatusResult response = billerPort.checkPaymentStatus(query);
      if (response == null || response.outcome() == null) {
        return BillerStatusResult.unknown("Biller returned an empty status response.");
      }
      return response;
    } catch (RuntimeException ex) {
      log.warn(
          "Status inquiry failed for payment {}; treating outcome as UNKNOWN",
          payment.getReference(),
          ex);
      return BillerStatusResult.unknown("Biller status inquiry failed.");
    }
  }

  private RecoveryOutcome confirm(Payment payment, BillerStatusResult response) {
    walletPort.captureHold(payment.getId());
    payment.complete(response.billerTransactionReference(), "RECOVERY_BILLER_CONFIRMED");
    Payment saved = paymentRepository.save(payment);
    agentCommissionService.creditOnCompletion(saved);
    eventPublisher.publishCompleted(saved);
    log.info("Recovered UNKNOWN payment {} as COMPLETED", saved.getReference());
    return RecoveryOutcome.CONFIRMED;
  }

  private RecoveryOutcome refuse(Payment payment, BillerStatusResult response) {
    String message = response.errorMessage() != null ? response.errorMessage() : REFUSED_MESSAGE;
    payment.fail(REFUSED_REASON_CODE, message, response.errorCode(), "RECOVERY_BILLER_REFUSED");
    Payment saved = paymentRepository.save(payment);
    eventPublisher.publishFailed(saved);
    refundService.refundFailedPayment(saved, REFUSAL_REFUND_REASON);
    log.info("Biller refused previously UNKNOWN payment {}; hold released", saved.getReference());
    return RecoveryOutcome.REFUSED_AND_REFUNDED;
  }

  private RecoveryOutcome scheduleNextAttempt(Payment payment, Instant now) {
    int completedAttempts = payment.getRetryCount() + 1;
    Optional<Instant> nextRetryAt = backoffPolicy.nextRetryAt(completedAttempts, now);

    payment.recordRetryAttempt(now, nextRetryAt.orElse(null));
    if (nextRetryAt.isEmpty()) {
      payment.markReconciliationRequired();
      log.warn(
          "Recovery retries exhausted for payment {}; flagged for reconciliation",
          payment.getReference());
    }
    paymentRepository.save(payment);

    return nextRetryAt.isPresent()
        ? RecoveryOutcome.RETRY_SCHEDULED
        : RecoveryOutcome.RETRIES_EXHAUSTED;
  }
}
