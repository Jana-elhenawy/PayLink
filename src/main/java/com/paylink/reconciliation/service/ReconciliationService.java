package com.paylink.reconciliation.service;

import com.paylink.payment.exception.InvalidPaymentRequestException;
import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.repository.PaymentRepository;
import com.paylink.reconciliation.dto.BillerSettlementReport;
import com.paylink.reconciliation.dto.ReconciliationDiscrepancyResponse;
import com.paylink.reconciliation.dto.ReconciliationRunResponse;
import com.paylink.reconciliation.dto.SettlementItem;
import com.paylink.reconciliation.entity.ReconciliationDiscrepancy;
import com.paylink.reconciliation.entity.ReconciliationRun;
import com.paylink.reconciliation.event.ReconciliationDiscrepancyDetectedEvent;
import com.paylink.reconciliation.model.DiscrepancyType;
import com.paylink.reconciliation.repository.ReconciliationRunRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Compares a biller settlement report with the PayLink payments created for the same biller and
 * date, persisting a run plus every discrepancy for manual resolution.
 *
 * <p>Reconciliation is read-only with respect to payment state: a biller that settled a FAILED or
 * UNKNOWN payment is flagged, never silently marked completed. Amounts are considered matching when
 * the settled amount equals either the bill amount (what the biller settles) or the total charged
 * to the customer.
 */
@Service
public class ReconciliationService {

  private static final Logger log = LoggerFactory.getLogger(ReconciliationService.class);

  private static final Set<String> PAID_STATUSES = Set.of("PAID", "CONFIRMED", "SETTLED");
  private static final int MAX_DETAILS_LENGTH = 500;

  private final PaymentRepository paymentRepository;
  private final ReconciliationRunRepository reconciliationRunRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public ReconciliationService(
      PaymentRepository paymentRepository,
      ReconciliationRunRepository reconciliationRunRepository,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.paymentRepository = paymentRepository;
    this.reconciliationRunRepository = reconciliationRunRepository;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /** Runs and persists one reconciliation for the supplied settlement report. */
  @Transactional
  public ReconciliationRunResponse runReconciliation(BillerSettlementReport report) {
    validate(report);
    Instant startedAt = Instant.now(clock);
    String billerCode = report.billerCode().trim();
    LocalDate settlementDate = report.settlementDate();

    Instant windowFrom = settlementDate.atStartOfDay(ZoneOffset.UTC).toInstant();
    Instant windowTo = settlementDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    List<Payment> payments =
        paymentRepository.findForBillerBetween(billerCode, windowFrom, windowTo);

    Map<String, Payment> paymentsByReference =
        payments.stream()
            .filter(payment -> payment.getReference() != null)
            .collect(
                Collectors.toMap(
                    Payment::getReference,
                    payment -> payment,
                    (first, second) -> first,
                    LinkedHashMap::new));

    ReconciliationRun run = ReconciliationRun.start(billerCode, settlementDate, startedAt);
    Set<String> reportedReferences = new HashSet<>();
    int matchedCount = 0;

    for (SettlementItem item : report.items()) {
      if (item == null) {
        continue;
      }
      String reference = normalize(item.paymentReference());
      if (reference == null) {
        continue;
      }
      reportedReferences.add(reference);
      if (!isPaid(item.billerStatus())) {
        continue;
      }

      Payment payment = paymentsByReference.get(reference);
      if (payment == null) {
        addDiscrepancy(
            run,
            null,
            reference,
            item.billerTransactionId(),
            DiscrepancyType.MISSING_IN_PAYLINK,
            item.billerStatus(),
            null,
            item.amount(),
            null,
            "Biller settled a reference that has no PayLink payment.");
        continue;
      }

      if (payment.getStatus() == PaymentStatus.FAILED) {
        addDiscrepancy(
            run,
            payment,
            reference,
            item.billerTransactionId(),
            DiscrepancyType.PAID_AT_BILLER_FAILED_IN_PAYLINK,
            item.billerStatus(),
            payment.getStatus().name(),
            item.amount(),
            payment.getBillAmount(),
            "Biller settled a payment that PayLink recorded as FAILED; manual resolution required.");
        continue;
      }

      if (payment.getStatus() == PaymentStatus.UNKNOWN) {
        addDiscrepancy(
            run,
            payment,
            reference,
            item.billerTransactionId(),
            DiscrepancyType.PAID_AT_BILLER_UNKNOWN_IN_PAYLINK,
            item.billerStatus(),
            payment.getStatus().name(),
            item.amount(),
            payment.getBillAmount(),
            "Biller settled a payment that PayLink still considers UNKNOWN.");
        continue;
      }

      if (payment.getStatus() != PaymentStatus.COMPLETED) {
        addDiscrepancy(
            run,
            payment,
            reference,
            item.billerTransactionId(),
            DiscrepancyType.STATUS_MISMATCH,
            item.billerStatus(),
            payment.getStatus().name(),
            item.amount(),
            payment.getBillAmount(),
            "Biller settled a payment that PayLink recorded as "
                + payment.getStatus().name()
                + "; manual resolution required.");
        continue;
      }

      if (!amountMatches(payment, item.amount())) {
        addDiscrepancy(
            run,
            payment,
            reference,
            item.billerTransactionId(),
            DiscrepancyType.AMOUNT_MISMATCH,
            item.billerStatus(),
            payment.getStatus().name(),
            item.amount(),
            payment.getBillAmount(),
            "Settled amount differs from the PayLink payment amount.");
        continue;
      }

      matchedCount++;
    }

    for (Payment payment : payments) {
      if (payment.getStatus() == PaymentStatus.COMPLETED
          && !reportedReferences.contains(payment.getReference())) {
        addDiscrepancy(
            run,
            payment,
            payment.getReference(),
            null,
            DiscrepancyType.MISSING_IN_BILLER,
            null,
            payment.getStatus().name(),
            null,
            payment.getBillAmount(),
            "PayLink completed a payment that is absent from the biller settlement report.");
      }
    }

    run.complete(report.items().size(), payments.size(), matchedCount, Instant.now(clock));
    ReconciliationRun saved = reconciliationRunRepository.saveAndFlush(run);
    publishDiscrepancyEvents(saved);

    log.info(
        "Reconciliation {} for biller {} on {} finished with {} discrepancies ({} critical)",
        saved.getId(),
        saved.getBillerCode(),
        saved.getSettlementDate(),
        saved.getDiscrepancyCount(),
        saved.getCriticalDiscrepancyCount());

    return toResponse(saved);
  }

  private static void validate(BillerSettlementReport report) {
    if (report == null) {
      throw new InvalidPaymentRequestException("Settlement report must not be null.");
    }
    if (report.billerCode() == null || report.billerCode().isBlank()) {
      throw new InvalidPaymentRequestException("billerCode must not be blank.");
    }
    if (report.settlementDate() == null) {
      throw new InvalidPaymentRequestException("settlementDate must not be null.");
    }
    if (report.items() == null) {
      throw new InvalidPaymentRequestException("items must not be null.");
    }
  }

  private static boolean isPaid(String billerStatus) {
    if (billerStatus == null) {
      return false;
    }
    return PAID_STATUSES.contains(billerStatus.trim().toUpperCase(Locale.ROOT));
  }

  private static boolean amountMatches(Payment payment, BigDecimal settledAmount) {
    if (settledAmount == null) {
      return false;
    }
    return settledAmount.compareTo(payment.getBillAmount()) == 0
        || settledAmount.compareTo(payment.getTotalAmount()) == 0;
  }

  private static String normalize(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    return value.trim();
  }

  private void addDiscrepancy(
      ReconciliationRun run,
      Payment payment,
      String paymentReference,
      String billerTransactionId,
      DiscrepancyType type,
      String billerStatus,
      String paylinkStatus,
      BigDecimal billerAmount,
      BigDecimal paylinkAmount,
      String details) {
    String safeDetails =
        details != null && details.length() > MAX_DETAILS_LENGTH
            ? details.substring(0, MAX_DETAILS_LENGTH)
            : details;
    run.addDiscrepancy(
        ReconciliationDiscrepancy.create(
            run,
            payment != null ? payment.getId() : null,
            paymentReference,
            billerTransactionId,
            type,
            billerStatus,
            paylinkStatus,
            billerAmount,
            paylinkAmount,
            safeDetails,
            Instant.now(clock)));
  }

  private void publishDiscrepancyEvents(ReconciliationRun run) {
    for (ReconciliationDiscrepancy discrepancy : run.getDiscrepancies()) {
      eventPublisher.publishEvent(
          new ReconciliationDiscrepancyDetectedEvent(
              run.getId(),
              run.getBillerCode(),
              run.getSettlementDate(),
              discrepancy.getPaymentReference(),
              discrepancy.getDiscrepancyType(),
              discrepancy.getSeverity(),
              discrepancy.getBillerAmount(),
              discrepancy.getPaylinkAmount(),
              discrepancy.getDetectedAt()));
    }
  }

  private static ReconciliationRunResponse toResponse(ReconciliationRun run) {
    List<ReconciliationDiscrepancyResponse> discrepancies =
        run.getDiscrepancies().stream()
            .map(
                discrepancy ->
                    new ReconciliationDiscrepancyResponse(
                        discrepancy.getId(),
                        discrepancy.getPaymentReference(),
                        discrepancy.getDiscrepancyType(),
                        discrepancy.getSeverity(),
                        discrepancy.getBillerStatus(),
                        discrepancy.getPaylinkStatus(),
                        discrepancy.getBillerAmount(),
                        discrepancy.getPaylinkAmount(),
                        discrepancy.getDetails()))
            .toList();

    return new ReconciliationRunResponse(
        run.getId(),
        run.getBillerCode(),
        run.getSettlementDate(),
        run.getStatus(),
        run.getBillerItemCount(),
        run.getPaylinkPaymentCount(),
        run.getMatchedCount(),
        run.getDiscrepancyCount(),
        run.getCriticalDiscrepancyCount(),
        discrepancies);
  }
}
