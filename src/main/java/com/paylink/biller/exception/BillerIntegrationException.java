package com.paylink.biller.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Integration configuration or provider routing error. */
public class BillerIntegrationException extends PayLinkException {

  public BillerIntegrationException(String code, String message, HttpStatus status) {
    super(code, message, status);
  }

  public static BillerIntegrationException noAdapter(String providerCode) {
    return new BillerIntegrationException(
        "BILLER_ADAPTER_MISSING",
        "No adapter is registered for provider " + providerCode,
        HttpStatus.SERVICE_UNAVAILABLE);
  }
}
