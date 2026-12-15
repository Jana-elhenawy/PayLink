package com.paylink.reconciliation.model;

/** Result status of a completed reconciliation run. */
public enum ReconciliationStatus {
  /** Every biller settlement line matched the corresponding PayLink payment. */
  COMPLETED,
  /** The run finished but recorded at least one discrepancy for manual resolution. */
  COMPLETED_WITH_DISCREPANCIES
}
