package com.paylink.payment.state;

import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import java.util.Set;

/** State Pattern contract governing allowed lifecycle transitions for a {@link Payment}. */
public interface PaymentState {

  PaymentStatus getStatus();

  Set<PaymentStatus> allowedTargets();

  default boolean isTerminal() {
    return getStatus().isTerminal();
  }

  void holdFunds(Payment payment, String holdReference, String trigger);

  void reject(Payment payment, String reasonCode, String reasonMessage, String trigger);

  void sendToBiller(Payment payment, String trigger);

  void complete(Payment payment, String billerTransactionReference, String trigger);

  void fail(
      Payment payment,
      String reasonCode,
      String reasonMessage,
      String billerErrorCode,
      String trigger);

  void markUnknown(Payment payment, String reasonMessage, String trigger);

  void refund(Payment payment, String trigger);
}
