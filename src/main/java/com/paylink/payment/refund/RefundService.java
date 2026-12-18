package com.paylink.payment.refund;

import com.paylink.payment.dto.RefundResponse;
import com.paylink.payment.event.PaymentLifecycleEventPublisher;
import com.paylink.payment.exception.InvalidPaymentRequestException;
import com.paylink.payment.exception.InvalidPaymentStateTransitionException;
import com.paylink.payment.exception.PaymentNotFoundException;
import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.port.WalletPort;
import com.paylink.payment.refund.entity.RefundRecord;
import com.paylink.payment.refund.repository.RefundRecordRepository;
import com.paylink.payment.repository.PaymentRepository;
import com.paylink.payment.state.PaymentStateFactory;
import com.paylink.payment.usage.service.DailyUsageService;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestrates refunds of definitively failed payments.
 *
 * <p>Only a {@code FAILED} payment may become {@code REFUNDED}; the State Pattern is consulted
 * before any money moves, so attempts to refund {@code UNKNOWN}, {@code COMPLETED}, or any other
 * state surface as {@link InvalidPaymentStateTransitionException} (HTTP 409). A persisted {@link
 * RefundRecord} makes repeated requests idempotent and guarantees {@link
 * WalletPort#releaseHold(Integer)} is issued at most once per payment.
 */
@Service
public class RefundService {

  private static final Logger log = LoggerFactory.getLogger(RefundService.class);

  private static final String DEFAULT_REASON = "REFUND_REQUESTED";
  private static final String REFUND_TRIGGER = "REFUND_REQUESTED";
  private static final int MAX_REASON_LENGTH = 255;

  private final PaymentRepository paymentRepository;
  private final RefundRecordRepository refundRecordRepository;
  private final WalletPort walletPort;
  private final DailyUsageService dailyUsageService;
  private final PaymentLifecycleEventPublisher eventPublisher;
  private final Clock clock;

  public RefundService(
      PaymentRepository paymentRepository,
      RefundRecordRepository refundRecordRepository,
      WalletPort walletPort,
      DailyUsageService dailyUsageService,
      PaymentLifecycleEventPublisher eventPublisher,
      Clock clock) {
    this.paymentRepository = paymentRepository;
    this.refundRecordRepository = refundRecordRepository;
    this.walletPort = walletPort;
    this.dailyUsageService = dailyUsageService;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /** Refunds a failed payment by identifier; repeated calls return the original record. */
  @Transactional
  public RefundResponse refundPayment(Integer paymentId, String reason) {
    Payment payment =
        paymentRepository
            .findById(paymentId)
            .orElseThrow(() -> new PaymentNotFoundException(String.valueOf(paymentId)));

    Optional<RefundRecord> existing = refundRecordRepository.findByPaymentId(paymentId);
    if (existing.isPresent()) {
      log.info("Refund already recorded for payment {}; returning existing record", paymentId);
      return toResponse(existing.get());
    }
    if (payment.getStatus() == PaymentStatus.REFUNDED) {
      // Payment was refunded before Part 3 records existed; never release the hold twice.
      return toResponse(recordPreviouslyRefunded(payment, reason));
    }
    return refundFailedPayment(payment, reason);
  }

  /**
   * Releases the hold of a payment that is already in {@code FAILED} and transitions it to {@code
   * REFUNDED} inside the caller's transaction.
   */
  @Transactional
  public RefundResponse refundFailedPayment(Payment payment, String reason) {
    if (payment == null || payment.getId() == null) {
      throw new InvalidPaymentRequestException(
          "A persisted payment is required to issue a refund.");
    }

    Optional<RefundRecord> existing = refundRecordRepository.findByPaymentId(payment.getId());
    if (existing.isPresent()) {
      return toResponse(existing.get());
    }

    requireRefundable(payment);
    String effectiveReason = normalizeReason(reason);

    boolean holdWasReleased = payment.isHoldReleased();
    if (!holdWasReleased) {
      walletPort.releaseHold(payment.getId());
      payment.markHoldReleased();
    }
    payment.refund(REFUND_TRIGGER);
    Payment saved = paymentRepository.save(payment);
    if (!holdWasReleased) {
      dailyUsageService.recordReleased(saved.getUserId(), saved.getBillAmount());
    }

    RefundRecord record =
        refundRecordRepository.save(
            RefundRecord.create(
                saved.getId(),
                saved.getReference(),
                saved.getTotalAmount(),
                effectiveReason,
                Instant.now(clock)));

    eventPublisher.publishRefunded(saved, saved.getTotalAmount(), effectiveReason);
    log.info("Refunded payment {} ({})", saved.getId(), saved.getReference());
    return toResponse(record);
  }

  private static void requireRefundable(Payment payment) {
    boolean refundAllowed =
        PaymentStateFactory.fromStatus(payment.getStatus())
            .allowedTargets()
            .contains(PaymentStatus.REFUNDED);
    if (!refundAllowed) {
      throw new InvalidPaymentStateTransitionException(payment.getStatus(), PaymentStatus.REFUNDED);
    }
  }

  private RefundRecord recordPreviouslyRefunded(Payment payment, String reason) {
    Instant refundedAt =
        payment.getUpdatedAt() != null ? payment.getUpdatedAt() : Instant.now(clock);
    return refundRecordRepository.save(
        RefundRecord.create(
            payment.getId(),
            payment.getReference(),
            payment.getTotalAmount(),
            normalizeReason(reason),
            refundedAt));
  }

  private static String normalizeReason(String reason) {
    if (reason == null || reason.isBlank()) {
      return DEFAULT_REASON;
    }
    String trimmed = reason.trim();
    if (trimmed.length() > MAX_REASON_LENGTH) {
      throw new InvalidPaymentRequestException(
          "Refund reason must not exceed " + MAX_REASON_LENGTH + " characters.");
    }
    return trimmed;
  }

  private static RefundResponse toResponse(RefundRecord record) {
    return new RefundResponse(
        record.getPaymentId(),
        record.getPaymentReference(),
        PaymentStatus.REFUNDED,
        record.getAmount(),
        record.getReason(),
        record.getRefundedAt());
  }
}
