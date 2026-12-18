package com.paylink.payment.fraud.handler;

import com.paylink.account.model.AccountProfile;
import com.paylink.account.model.AccountTier;
import com.paylink.account.port.AccountProfilePort;
import com.paylink.payment.exception.PaymentRejectedException;
import com.paylink.payment.fraud.PaymentValidationContext;
import com.paylink.payment.fraud.PaymentValidationHandler;
import com.paylink.payment.usage.service.DailyUsageService;
import java.math.BigDecimal;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Enforces the 5,000 EGP BASIC and 30,000 EGP VERIFIED daily payment limits. */
@Component
@Order(30)
public class DailyLimitHandler implements PaymentValidationHandler {

  private static final BigDecimal BASIC_DAILY_LIMIT = new BigDecimal("5000.00");
  private static final BigDecimal VERIFIED_DAILY_LIMIT = new BigDecimal("30000.00");

  private final AccountProfilePort accountProfilePort;
  private final DailyUsageService dailyUsageService;

  public DailyLimitHandler(
      AccountProfilePort accountProfilePort, DailyUsageService dailyUsageService) {
    this.accountProfilePort = accountProfilePort;
    this.dailyUsageService = dailyUsageService;
  }

  @Override
  public void validate(PaymentValidationContext context) {
    AccountProfile profile = accountProfilePort.getProfile(context.userId());
    AccountTier tier =
        profile != null && profile.tier() != null ? profile.tier() : AccountTier.BASIC;
    BigDecimal dailyLimit = tier == AccountTier.VERIFIED ? VERIFIED_DAILY_LIMIT : BASIC_DAILY_LIMIT;

    BigDecimal projectedTotal =
        dailyUsageService.currentTotal(context.userId()).add(context.billAmount());
    if (projectedTotal.compareTo(dailyLimit) > 0) {
      throw new PaymentRejectedException(
          "DAILY_LIMIT_EXCEEDED",
          "Daily payment limit of " + dailyLimit.toPlainString() + " EGP would be exceeded.",
          HttpStatus.BAD_REQUEST);
    }
  }
}
