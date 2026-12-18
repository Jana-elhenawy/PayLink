package com.paylink.payment.callback;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.paylink.payment.port.BillerPort.BillerOutcome;
import com.paylink.payment.port.CallbackProcessingStatusPort;
import com.paylink.payment.port.PaymentCallbackEvent;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class PaymentCallbackEventListenerTest {

  @Test
  void processingFailureIsRecordedAndPropagated() {
    PaymentCallbackEventProcessor processor = mock(PaymentCallbackEventProcessor.class);
    CallbackProcessingStatusPort statusPort = mock(CallbackProcessingStatusPort.class);
    PaymentCallbackEvent event =
        new PaymentCallbackEvent(
            "E:1", "EXT-1", "PAY-1", BillerOutcome.CONFIRMED, null, null, null, Instant.now());
    doThrow(new IllegalStateException("wallet unavailable")).when(processor).apply(event);

    PaymentCallbackEventListener listener = new PaymentCallbackEventListener(processor, statusPort);

    assertThatThrownBy(() -> listener.onPaymentCallback(event))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("wallet unavailable");
    verify(statusPort).markFailed("E:1", "CALLBACK_PROCESSING_FAILED");
  }

  @Test
  void successfulProcessingDoesNotMarkFailure() {
    PaymentCallbackEventProcessor processor = mock(PaymentCallbackEventProcessor.class);
    CallbackProcessingStatusPort statusPort = mock(CallbackProcessingStatusPort.class);
    PaymentCallbackEvent event =
        new PaymentCallbackEvent(
            "E:2", "EXT-2", "PAY-2", BillerOutcome.REFUSED, null, null, null, Instant.now());

    new PaymentCallbackEventListener(processor, statusPort).onPaymentCallback(event);

    verify(processor).apply(event);
    org.mockito.Mockito.verifyNoInteractions(statusPort);
  }
}
