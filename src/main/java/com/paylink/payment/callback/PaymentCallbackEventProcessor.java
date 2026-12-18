package com.paylink.payment.callback;

import com.paylink.payment.commission.service.AgentCommissionService;
import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.port.CallbackProcessingStatusPort;
import com.paylink.payment.port.PaymentCallbackEvent;
import com.paylink.payment.port.WalletPort;
import com.paylink.payment.repository.PaymentRepository;
import com.paylink.payment.service.PaymentPersistenceService;
import com.paylink.payment.usage.service.DailyUsageService;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Applies normalized callback outcomes to a payment without repeating financial operations. */
@Service
public class PaymentCallbackEventProcessor {

  private static final Logger log = LoggerFactory.getLogger(PaymentCallbackEventProcessor.class);

  private final PaymentRepository paymentRepository;
  private final PaymentPersistenceService persistenceService;
  private final WalletPort walletPort;
  private final AgentCommissionService agentCommissionService;
  private final DailyUsageService dailyUsageService;
  private final CallbackProcessingStatusPort processingStatusPort;

  public PaymentCallbackEventProcessor(
      PaymentRepository paymentRepository,
      PaymentPersistenceService persistenceService,
      WalletPort walletPort,
      AgentCommissionService agentCommissionService,
      DailyUsageService dailyUsageService,
      CallbackProcessingStatusPort processingStatusPort) {
    this.paymentRepository = paymentRepository;
    this.persistenceService = persistenceService;
    this.walletPort = walletPort;
    this.agentCommissionService = agentCommissionService;
    this.dailyUsageService = dailyUsageService;
    this.processingStatusPort = processingStatusPort;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void apply(PaymentCallbackEvent event) {
    if (event == null || event.outcome() == null || event.paymentReference() == null) {
      return;
    }

    Optional<Payment> payment =
        paymentRepository.findByReferenceForUpdate(event.paymentReference().trim());
    if (payment.isEmpty()) {
      log.warn("Ignoring callback for unknown payment reference {}", event.paymentReference());
      processingStatusPort.markApplied(event.eventKey());
      return;
    }

    switch (event.outcome()) {
      case CONFIRMED -> confirm(payment.get(), event);
      case REFUSED -> refuse(payment.get(), event);
      case ACCEPTED, UNKNOWN -> processingStatusPort.markApplied(event.eventKey());
    }
  }

  private void confirm(Payment payment, PaymentCallbackEvent event) {
    if (!isActionable(payment, event)) {
      return;
    }

    walletPort.captureHold(payment.getId());
    payment.complete(event.billerTransactionReference(), "TOPUPNET_CALLBACK_CONFIRMED");
    Payment saved = persistenceService.save(payment);
    agentCommissionService.creditOnCompletion(saved);
    processingStatusPort.markApplied(event.eventKey());
  }

  private void refuse(Payment payment, PaymentCallbackEvent event) {
    if (!isActionable(payment, event)) {
      return;
    }

    String reasonCode =
        event.errorCode() != null && !event.errorCode().isBlank()
            ? event.errorCode()
            : "BILLER_REFUSED";
    String reasonMessage =
        event.errorMessage() != null && !event.errorMessage().isBlank()
            ? event.errorMessage()
            : "Biller refused the payment.";

    payment.fail(reasonCode, reasonMessage, reasonCode, "TOPUPNET_CALLBACK_REFUSED");
    if (!payment.isHoldReleased()) {
      walletPort.releaseHold(payment.getId());
      payment.markHoldReleased();
      dailyUsageService.recordReleased(payment.getUserId(), payment.getBillAmount());
    }
    persistenceService.save(payment);
    processingStatusPort.markApplied(event.eventKey());
  }

  private boolean isActionable(Payment payment, PaymentCallbackEvent event) {
    PaymentStatus status = payment.getStatus();
    if (status == PaymentStatus.SENT_TO_BILLER || status == PaymentStatus.UNKNOWN) {
      return true;
    }
    String reason =
        status.isTerminal() || status == PaymentStatus.FAILED
            ? "CALLBACK_CONFLICTS_WITH_FINAL_STATE"
            : "CALLBACK_STATE_NOT_ACTIONABLE";
    log.info(
        "Ignoring {} callback {} for payment {} in state {}",
        event.outcome(),
        event.eventKey(),
        payment.getReference(),
        status);
    processingStatusPort.markIgnored(event.eventKey(), reason);
    return false;
  }
}
