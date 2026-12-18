package com.paylink.payment.service;

import com.paylink.payment.commission.service.AgentCommissionService;
import com.paylink.payment.dto.BillInquiryRequest;
import com.paylink.payment.dto.BillInquiryResponse;
import com.paylink.payment.dto.CreatePaymentRequest;
import com.paylink.payment.dto.PaymentResponse;
import com.paylink.payment.dto.PaymentStateTransitionDto;
import com.paylink.payment.dto.PaymentStatusResponse;
import com.paylink.payment.event.PaymentLifecycleEventPublisher;
import com.paylink.payment.exception.BillInquiryException;
import com.paylink.payment.exception.IdempotencyKeyRequiredException;
import com.paylink.payment.exception.IdempotencyKeyReusedException;
import com.paylink.payment.exception.InvalidPaymentRequestException;
import com.paylink.payment.exception.PaymentNotFoundException;
import com.paylink.payment.exception.PaymentRejectedException;
import com.paylink.payment.fraud.PaymentValidationChain;
import com.paylink.payment.fraud.PaymentValidationContext;
import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStateTransition;
import com.paylink.payment.port.BillerPort;
import com.paylink.payment.port.BillerPort.BillerInquiryCommand;
import com.paylink.payment.port.BillerPort.BillerInquiryResult;
import com.paylink.payment.port.BillerPort.BillerOutcome;
import com.paylink.payment.port.BillerPort.BillerPaymentCommand;
import com.paylink.payment.port.BillerPort.BillerPaymentResult;
import com.paylink.payment.port.FeeCalculationPort;
import com.paylink.payment.port.WalletPort;
import com.paylink.payment.port.WalletPort.HoldFundsResult;
import com.paylink.payment.repository.PaymentRepository;
import com.paylink.payment.usage.service.DailyUsageService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Coordinates bill inquiry, idempotent payment creation, lifecycle state transitions, and payment
 * retrieval across Wallet, Biller, and Fee boundaries.
 */
@Service
public class PaymentService {

  private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
  private static final String CURRENCY_EGP = "EGP";

  private final PaymentRepository paymentRepository;
  private final PaymentPersistenceService persistenceService;
  private final WalletPort walletPort;
  private final BillerPort billerPort;
  private final FeeCalculationPort feeCalculationPort;
  private final PaymentValidationChain validationChain;
  private final AgentCommissionService agentCommissionService;
  private final DailyUsageService dailyUsageService;
  private final RequestHashCalculator requestHashCalculator;
  private final PaymentLifecycleEventPublisher eventPublisher;

  @Autowired
  public PaymentService(
      PaymentRepository paymentRepository,
      PaymentPersistenceService persistenceService,
      WalletPort walletPort,
      BillerPort billerPort,
      FeeCalculationPort feeCalculationPort,
      PaymentValidationChain validationChain,
      AgentCommissionService agentCommissionService,
      DailyUsageService dailyUsageService,
      RequestHashCalculator requestHashCalculator,
      PaymentLifecycleEventPublisher eventPublisher) {
    this.paymentRepository = paymentRepository;
    this.persistenceService = persistenceService;
    this.walletPort = walletPort;
    this.billerPort = billerPort;
    this.feeCalculationPort = feeCalculationPort;
    this.validationChain = validationChain;
    this.agentCommissionService = agentCommissionService;
    this.dailyUsageService = dailyUsageService;
    this.requestHashCalculator = requestHashCalculator;
    this.eventPublisher = eventPublisher;
  }

  /**
   * Backward-compatible constructor for callers that predate Part 3 domain events.
   *
   * <p>Payments handled through this constructor behave exactly as before; only lifecycle events
   * are omitted.
   */
  public PaymentService(
      PaymentRepository paymentRepository,
      PaymentPersistenceService persistenceService,
      WalletPort walletPort,
      BillerPort billerPort,
      FeeCalculationPort feeCalculationPort,
      PaymentValidationChain validationChain,
      AgentCommissionService agentCommissionService,
      DailyUsageService dailyUsageService,
      RequestHashCalculator requestHashCalculator) {
    this(
        paymentRepository,
        persistenceService,
        walletPort,
        billerPort,
        feeCalculationPort,
        validationChain,
        agentCommissionService,
        dailyUsageService,
        requestHashCalculator,
        PaymentLifecycleEventPublisher.noOp());
  }

  public BillInquiryResponse inquireBill(BillInquiryRequest request) {
    if (request == null) {
      throw new InvalidPaymentRequestException("Inquiry request must not be null");
    }
    BillerInquiryResult inquiryResult;
    try {
      inquiryResult =
          billerPort.inquire(
              new BillerInquiryCommand(
                  request.billerCode().trim(),
                  request.serviceCode().trim(),
                  request.accountIdentifier().trim(),
                  request.amount()));
    } catch (RuntimeException ex) {
      log.warn(
          "Biller inquiry failed for biller={} service={}",
          request.billerCode(),
          request.serviceCode(),
          ex);
      throw new BillInquiryException(
          "BILLER_UNAVAILABLE", "Biller did not respond in time.", HttpStatus.SERVICE_UNAVAILABLE);
    }

    if (inquiryResult == null) {
      throw new BillInquiryException(
          "BILLER_UNAVAILABLE",
          "Biller did not return a response.",
          HttpStatus.SERVICE_UNAVAILABLE);
    }
    if (!inquiryResult.billFound()) {
      String errorCode =
          inquiryResult.errorCode() != null && !inquiryResult.errorCode().isBlank()
              ? inquiryResult.errorCode().trim()
              : "BILLER_UNAVAILABLE";
      String message =
          inquiryResult.errorMessage() != null
              ? inquiryResult.errorMessage()
              : "Biller could not complete the bill inquiry.";
      throw new BillInquiryException(errorCode, message, mapInquiryErrorStatus(errorCode));
    }

    BigDecimal billAmount = normalizeScale(inquiryResult.billAmount(), "billAmount");
    BigDecimal fee =
        normalizeScale(
            feeCalculationPort.calculateFee(
                inquiryResult.billerCode(), inquiryResult.serviceCode(), billAmount),
            "fee");
    BigDecimal totalAmount = billAmount.add(fee).setScale(2, RoundingMode.UNNECESSARY);

    return new BillInquiryResponse(
        inquiryResult.billerCode(),
        inquiryResult.serviceCode(),
        inquiryResult.accountIdentifier(),
        billAmount,
        fee,
        totalAmount,
        CURRENCY_EGP,
        inquiryResult.billerReference());
  }

  public PaymentResponse createPayment(CreatePaymentRequest request) {
    if (request == null) {
      throw new InvalidPaymentRequestException("Payment request must not be null");
    }
    if (request.idempotencyKey() == null || request.idempotencyKey().isBlank()) {
      throw new IdempotencyKeyRequiredException();
    }

    String idempotencyKey = request.idempotencyKey().trim();
    String requestHash = requestHashCalculator.hash(request);

    Optional<Payment> existingPayment = paymentRepository.findByIdempotencyKey(idempotencyKey);
    if (existingPayment.isPresent()) {
      return resolveDuplicateRequest(existingPayment.get(), idempotencyKey, requestHash);
    }

    BigDecimal billAmount = normalizeScale(request.amount(), "amount");
    BigDecimal feeAmount =
        normalizeScale(
            feeCalculationPort.calculateFee(
                request.billerCode().trim(), request.serviceCode().trim(), billAmount),
            "fee");

    Payment initiated =
        Payment.initiate(
            generateReference(),
            idempotencyKey,
            requestHash,
            request.userId(),
            request.walletId(),
            request.billerCode(),
            request.serviceCode(),
            request.accountIdentifier(),
            billAmount,
            feeAmount,
            request.agentId(),
            request.agentWalletId());

    Payment persisted;
    try {
      persisted = persistenceService.createInitiatedPayment(initiated);
    } catch (DataIntegrityViolationException ex) {
      log.info("Concurrent duplicate detected for idempotencyKey={}", idempotencyKey);
      Payment winner = paymentRepository.findByIdempotencyKey(idempotencyKey).orElseThrow(() -> ex);
      return resolveDuplicateRequest(winner, idempotencyKey, requestHash);
    }

    return processInitiatedPayment(persisted);
  }

  @Transactional(readOnly = true)
  public PaymentResponse getPaymentById(Integer id) {
    Payment payment =
        paymentRepository
            .findById(id)
            .orElseThrow(() -> new PaymentNotFoundException(String.valueOf(id)));
    return toPaymentResponse(payment);
  }

  @Transactional(readOnly = true)
  public PaymentResponse getPaymentByReference(String reference) {
    Payment payment =
        paymentRepository
            .findByReference(reference)
            .orElseThrow(() -> new PaymentNotFoundException(reference));
    return toPaymentResponse(payment);
  }

  @Transactional(readOnly = true)
  public PaymentStatusResponse getPaymentStatusById(Integer id) {
    Payment payment =
        paymentRepository
            .findById(id)
            .orElseThrow(() -> new PaymentNotFoundException(String.valueOf(id)));
    return toStatusResponse(payment);
  }

  @Transactional(readOnly = true)
  public PaymentStatusResponse getPaymentStatusByReference(String reference) {
    Payment payment =
        paymentRepository
            .findByReference(reference)
            .orElseThrow(() -> new PaymentNotFoundException(reference));
    return toStatusResponse(payment);
  }

  /**
   * Modular hold-release operation for definitively {@code FAILED} payments. Exposed so Part 3
   * (Refund Management) or asynchronous refusal handlers can release held funds without coupling
   * refund execution directly into initial payment creation.
   */
  public PaymentResponse releaseHoldForFailedPayment(Integer paymentId, String trigger) {
    return persistenceService.executeInTransaction(
        () -> {
          Payment payment =
              paymentRepository
                  .findById(paymentId)
                  .orElseThrow(() -> new PaymentNotFoundException(String.valueOf(paymentId)));
          if (!payment.isHoldReleased()) {
            walletPort.releaseHold(payment.getId());
            payment.markHoldReleased();
            dailyUsageService.recordReleased(payment.getUserId(), payment.getBillAmount());
          }
          payment.refund(trigger != null ? trigger : "HOLD_RELEASED");
          Payment saved = persistenceService.save(payment);
          eventPublisher.publishRefunded(saved, saved.getTotalAmount(), "HOLD_RELEASED");
          return toPaymentResponse(saved);
        });
  }

  private PaymentResponse processInitiatedPayment(Payment payment) {
    try {
      validationChain.validate(
          new PaymentValidationContext(
              payment.getUserId(), payment.getWalletId(), payment.getBillAmount()));
    } catch (PaymentRejectedException ex) {
      payment.reject(ex.getCode(), ex.getMessage(), "FINANCIAL_CONTROL_REJECTED");
      persistenceService.save(payment);
      throw ex;
    }

    HoldFundsResult holdResult =
        walletPort.holdFunds(payment.getWalletId(), payment.getId(), payment.getTotalAmount());

    if (holdResult == null || !holdResult.success()) {
      String reasonCode =
          holdResult != null && holdResult.failureReasonCode() != null
              ? holdResult.failureReasonCode()
              : "INSUFFICIENT_FUNDS";
      String reasonMessage =
          holdResult != null && holdResult.failureMessage() != null
              ? holdResult.failureMessage()
              : "Wallet funds hold was rejected.";
      payment.reject(reasonCode, reasonMessage, "WALLET_HOLD_REJECTED");
      return toPaymentResponse(persistenceService.save(payment));
    }

    Payment sentPayment =
        persistenceService.executeInTransaction(
            () -> {
              payment.holdFunds(holdResult.holdReference(), "WALLET_HOLD_CONFIRMED");
              payment.sendToBiller("BILLER_DISPATCHED");
              Payment saved = persistenceService.save(payment);
              dailyUsageService.recordHeld(payment.getUserId(), payment.getBillAmount());
              return saved;
            });

    BillerPaymentResult billerResult = dispatchToBillerSafely(sentPayment);
    return applyBillerResult(sentPayment, billerResult);
  }

  private BillerPaymentResult dispatchToBillerSafely(Payment payment) {
    try {
      BillerPaymentResult result =
          billerPort.submitPayment(
              new BillerPaymentCommand(
                  payment.getReference(),
                  payment.getBillerCode(),
                  payment.getServiceCode(),
                  payment.getAccountIdentifier(),
                  payment.getBillAmount()));
      if (result == null || result.status() == null) {
        return new BillerPaymentResult(
            BillerOutcome.UNKNOWN, null, null, "Biller returned an empty response.");
      }
      return result;
    } catch (RuntimeException ex) {
      log.warn(
          "Biller submission failed without definitive refusal for payment {}",
          payment.getReference(),
          ex);
      return new BillerPaymentResult(
          BillerOutcome.UNKNOWN, null, null, "Biller communication timed out or failed.");
    }
  }

  private PaymentResponse applyBillerResult(Payment payment, BillerPaymentResult billerResult) {
    return switch (billerResult.status()) {
      case CONFIRMED ->
          persistenceService.executeInTransaction(
              () -> {
                walletPort.captureHold(payment.getId());
                payment.complete(billerResult.billerTransactionReference(), "BILLER_CONFIRMED");
                Payment saved = persistenceService.save(payment);
                agentCommissionService.creditOnCompletion(saved);
                eventPublisher.publishCompleted(saved);
                return toPaymentResponse(saved);
              });
      case ACCEPTED -> toPaymentResponse(payment);
      case REFUSED ->
          persistenceService.executeInTransaction(
              () -> {
                String message =
                    billerResult.errorMessage() != null
                        ? billerResult.errorMessage()
                        : "Biller refused the payment.";
                payment.fail("BILLER_REFUSED", message, billerResult.errorCode(), "BILLER_REFUSED");
                if (!payment.isHoldReleased()) {
                  walletPort.releaseHold(payment.getId());
                  payment.markHoldReleased();
                  dailyUsageService.recordReleased(payment.getUserId(), payment.getBillAmount());
                }
                Payment saved = persistenceService.save(payment);
                eventPublisher.publishFailed(saved);
                return toPaymentResponse(saved);
              });
      case UNKNOWN ->
          persistenceService.executeInTransaction(
              () -> {
                String message =
                    billerResult.errorMessage() != null
                        ? billerResult.errorMessage()
                        : "Biller outcome is unknown.";
                payment.markUnknown(message, "BILLER_OUTCOME_UNKNOWN");
                return toPaymentResponse(persistenceService.save(payment));
              });
    };
  }

  private PaymentResponse resolveDuplicateRequest(
      Payment existing, String idempotencyKey, String requestHash) {
    if (!Objects.equals(existing.getRequestHash(), requestHash)) {
      throw new IdempotencyKeyReusedException(idempotencyKey);
    }
    return toPaymentResponse(existing);
  }

  private static HttpStatus mapInquiryErrorStatus(String errorCode) {
    return switch (errorCode) {
      case "BILL_NOT_FOUND", "NOT_FOUND" -> HttpStatus.NOT_FOUND;
      case "BILLER_UNAVAILABLE", "AQUACO_SOAP_FAULT" -> HttpStatus.SERVICE_UNAVAILABLE;
      default -> HttpStatus.BAD_REQUEST;
    };
  }

  private static BigDecimal normalizeScale(BigDecimal value, String fieldName) {
    if (value == null) {
      throw new InvalidPaymentRequestException(fieldName + " must not be null");
    }
    BigDecimal stripped = value.stripTrailingZeros();
    if (stripped.scale() > 2) {
      throw new InvalidPaymentRequestException(fieldName + " must have at most two decimal places");
    }
    return value.setScale(2, RoundingMode.UNNECESSARY);
  }

  private static String generateReference() {
    return "PAY-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
  }

  private static PaymentResponse toPaymentResponse(Payment payment) {
    return new PaymentResponse(
        payment.getId(),
        payment.getReference(),
        payment.getIdempotencyKey(),
        payment.getUserId(),
        payment.getWalletId(),
        payment.getAgentId(),
        payment.getAgentWalletId(),
        payment.getBillerCode(),
        payment.getServiceCode(),
        payment.getAccountIdentifier(),
        payment.getBillAmount(),
        payment.getFeeAmount(),
        payment.getTotalAmount(),
        CURRENCY_EGP,
        payment.getStatus(),
        payment.getReasonCode(),
        payment.getReasonMessage(),
        payment.getCreatedAt(),
        payment.getUpdatedAt());
  }

  private static PaymentStatusResponse toStatusResponse(Payment payment) {
    List<PaymentStateTransitionDto> transitions =
        payment.getTransitions().stream().map(PaymentService::toTransitionDto).toList();
    return new PaymentStatusResponse(
        payment.getId(),
        payment.getReference(),
        payment.getStatus(),
        payment.getReasonCode(),
        payment.getReasonMessage(),
        payment.getUpdatedAt(),
        transitions);
  }

  private static PaymentStateTransitionDto toTransitionDto(PaymentStateTransition transition) {
    return new PaymentStateTransitionDto(
        transition.getFromState(),
        transition.getToState(),
        transition.getTriggerEvent(),
        transition.getReason(),
        transition.getTransitionedAt());
  }
}
