package com.paylink.payment.fraud;

import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Ordered pre-payment validation chain.
 *
 * <p>Handlers are injected in Spring {@code @Order} order and execution stops at the first
 * rejection. The chain is invoked before any wallet hold or biller dispatch.
 */
@Component
public class PaymentValidationChain {

  private final List<PaymentValidationHandler> handlers;

  public PaymentValidationChain(List<PaymentValidationHandler> handlers) {
    this.handlers = List.copyOf(handlers);
  }

  public void validate(PaymentValidationContext context) {
    for (PaymentValidationHandler handler : handlers) {
      handler.validate(context);
    }
  }
}
