package com.paylink.biller.contract;

/** Result of processing one provider callback. */
public enum CallbackHandlingResult {
  PROCESSED,
  DUPLICATE,
  IGNORED,
  REJECTED
}
