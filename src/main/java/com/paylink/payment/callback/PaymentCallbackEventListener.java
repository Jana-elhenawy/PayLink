package com.paylink.payment.callback;

import com.paylink.payment.port.CallbackProcessingStatusPort;
import com.paylink.payment.port.PaymentCallbackEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Consumes durable callback events after the callback record has committed. */
@Component
public class PaymentCallbackEventListener {

  private static final Logger log = LoggerFactory.getLogger(PaymentCallbackEventListener.class);

  private final PaymentCallbackEventProcessor processor;
  private final CallbackProcessingStatusPort processingStatusPort;

  public PaymentCallbackEventListener(
      PaymentCallbackEventProcessor processor, CallbackProcessingStatusPort processingStatusPort) {
    this.processor = processor;
    this.processingStatusPort = processingStatusPort;
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onPaymentCallback(PaymentCallbackEvent event) {
    try {
      processor.apply(event);
    } catch (RuntimeException ex) {
      processingStatusPort.markFailed(event.eventKey(), "CALLBACK_PROCESSING_FAILED");
      log.error(
          "Failed to apply callback {} for payment {}",
          event.eventKey(),
          event.paymentReference(),
          ex);
      throw ex;
    }
  }
}
