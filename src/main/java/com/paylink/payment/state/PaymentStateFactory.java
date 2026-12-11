package com.paylink.payment.state;

import com.paylink.payment.model.PaymentStatus;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** Registry resolving each {@link PaymentStatus} to its stateless {@link PaymentState} handler. */
public final class PaymentStateFactory {

  private static final Map<PaymentStatus, PaymentState> STATES = buildStates();

  private PaymentStateFactory() {}

  public static PaymentState fromStatus(PaymentStatus status) {
    Objects.requireNonNull(status, "status must not be null");
    PaymentState state = STATES.get(status);
    if (state == null) {
      throw new IllegalStateException("No PaymentState registered for status: " + status);
    }
    return state;
  }

  private static Map<PaymentStatus, PaymentState> buildStates() {
    EnumMap<PaymentStatus, PaymentState> map = new EnumMap<>(PaymentStatus.class);
    map.put(PaymentStatus.INITIATED, new InitiatedState());
    map.put(PaymentStatus.FUNDS_HELD, new FundsHeldState());
    map.put(PaymentStatus.SENT_TO_BILLER, new SentToBillerState());
    map.put(PaymentStatus.COMPLETED, new CompletedState());
    map.put(PaymentStatus.FAILED, new FailedState());
    map.put(PaymentStatus.UNKNOWN, new UnknownState());
    map.put(PaymentStatus.REJECTED, new RejectedState());
    map.put(PaymentStatus.REFUNDED, new RefundedState());
    return Map.copyOf(map);
  }
}
