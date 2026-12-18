package com.paylink.payment.fraud.handler;

import com.paylink.payment.exception.PaymentRejectedException;
import com.paylink.payment.fraud.PaymentValidationContext;
import com.paylink.payment.fraud.PaymentValidationHandler;
import java.math.BigDecimal;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Enforces the 5.00 EGP minimum and 10,000.00 EGP maximum single-payment amount. */
@Component
@Order(20)
public class SinglePaymentLimitHandler implements PaymentValidationHandler {

  private static final BigDecimal MINIMUM_AMOUNT = new BigDecimal("5.00");
  private static final BigDecimal MAXIMUM_AMOUNT = new BigDecimal("10000.00");

  @Override
  public void validate(PaymentValidationContext context) {
    BigDecimal amount = context.billAmount();
    if (amount.compareTo(MINIMUM_AMOUNT) < 0) {
      throw new PaymentRejectedException(
          "PAYMENT_AMOUNT_TOO_LOW",
          "Payment amount must be at least 5.00 EGP.",
          HttpStatus.BAD_REQUEST);
    }
    if (amount.compareTo(MAXIMUM_AMOUNT) > 0) {
      throw new PaymentRejectedException(
          "PAYMENT_AMOUNT_TOO_HIGH",
          "Payment amount must not exceed 10,000.00 EGP.",
          HttpStatus.BAD_REQUEST);
    }
  }
}
