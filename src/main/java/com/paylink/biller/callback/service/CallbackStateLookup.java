package com.paylink.biller.callback.service;

import java.util.Optional;

/**
 * Optional seam for Mazen's payment module to expose current payment state to callback handling.
 */
public interface CallbackStateLookup {

  Optional<CallbackPaymentState> findByReference(String paymentReference);

  record CallbackPaymentState(String status, boolean finalState) {}
}
