package com.paylink.payment.fraud.handler;

import com.paylink.account.model.AccountProfile;
import com.paylink.account.port.AccountProfilePort;
import com.paylink.payment.exception.PaymentRejectedException;
import com.paylink.payment.fraud.PaymentValidationContext;
import com.paylink.payment.fraud.PaymentValidationHandler;
import com.paylink.payment.fraud.repository.VelocityBlockRepository;
import java.time.Clock;
import java.time.Instant;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Rejects payments for blocked accounts or users under an active velocity block. */
@Component
@Order(10)
public class BlockedAccountHandler implements PaymentValidationHandler {

  private final AccountProfilePort accountProfilePort;
  private final VelocityBlockRepository velocityBlockRepository;
  private final Clock clock;

  public BlockedAccountHandler(
      AccountProfilePort accountProfilePort,
      VelocityBlockRepository velocityBlockRepository,
      Clock clock) {
    this.accountProfilePort = accountProfilePort;
    this.velocityBlockRepository = velocityBlockRepository;
    this.clock = clock;
  }

  @Override
  public void validate(PaymentValidationContext context) {
    Instant now = clock.instant();
    AccountProfile profile = accountProfilePort.getProfile(context.userId());

    if (profile != null) {
      if (profile.blocked()) {
        throw blocked();
      }
      if (profile.blockedUntil() != null && profile.blockedUntil().isAfter(now)) {
        throw blocked();
      }
    }

    boolean velocityBlocked =
        velocityBlockRepository
            .findFirstByUserIdAndBlockedUntilAfterOrderByBlockedUntilDesc(context.userId(), now)
            .isPresent();
    if (velocityBlocked) {
      throw blocked();
    }
  }

  private static PaymentRejectedException blocked() {
    return new PaymentRejectedException(
        "ACCOUNT_BLOCKED",
        "Account is blocked or temporarily restricted from making payments.",
        HttpStatus.FORBIDDEN);
  }
}
