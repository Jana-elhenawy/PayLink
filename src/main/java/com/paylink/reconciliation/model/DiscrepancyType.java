package com.paylink.reconciliation.model;

/** Kind of mismatch detected between a biller settlement report and PayLink records. */
public enum DiscrepancyType {
  /** Biller settled a payment that PayLink recorded as definitively FAILED. */
  PAID_AT_BILLER_FAILED_IN_PAYLINK(DiscrepancySeverity.CRITICAL),
  /** Biller settled a payment that PayLink still considers UNKNOWN. */
  PAID_AT_BILLER_UNKNOWN_IN_PAYLINK(DiscrepancySeverity.HIGH),
  /** Biller settled a payment that PayLink holds in another non-COMPLETED state. */
  STATUS_MISMATCH(DiscrepancySeverity.HIGH),
  /** Both sides know the payment but the settled amount differs from PayLink money. */
  AMOUNT_MISMATCH(DiscrepancySeverity.MEDIUM),
  /** Biller reports a reference that has no PayLink payment. */
  MISSING_IN_PAYLINK(DiscrepancySeverity.HIGH),
  /** PayLink completed a payment that is absent from the biller settlement report. */
  MISSING_IN_BILLER(DiscrepancySeverity.HIGH);

  private final DiscrepancySeverity severity;

  DiscrepancyType(DiscrepancySeverity severity) {
    this.severity = severity;
  }

  public DiscrepancySeverity severity() {
    return severity;
  }
}
