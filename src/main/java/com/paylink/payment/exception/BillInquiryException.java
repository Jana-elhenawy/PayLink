package com.paylink.payment.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Thrown when a bill inquiry fails due to biller unavailability or unknown account. */
public class BillInquiryException extends PayLinkException {

  public BillInquiryException(String code, String message, HttpStatus status) {
    super(code, message, status);
  }
}
