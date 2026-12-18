package com.paylink.payment.fraud.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paylink.account.model.AccountProfile;
import com.paylink.account.model.AccountTier;
import com.paylink.account.port.AccountProfilePort;
import com.paylink.payment.exception.PaymentRejectedException;
import com.paylink.payment.fraud.PaymentValidationContext;
import com.paylink.payment.usage.service.DailyUsageService;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** TDD Red Phase: BASIC and VERIFIED daily payment limits. */
class DailyLimitHandlerTest {

  private static final Integer USER_ID = 1;

  private final AccountProfilePort accountProfilePort = mock(AccountProfilePort.class);
  private final DailyUsageService dailyUsageService = mock(DailyUsageService.class);
  private DailyLimitHandler handler;

  @BeforeEach
  void setUp() {
    handler = new DailyLimitHandler(accountProfilePort, dailyUsageService);
  }

  @Test
  @DisplayName("BASIC accounts may reach exactly the 5,000.00 EGP daily limit")
  void shouldAllowBasicAccountAtDailyLimit() {
    when(accountProfilePort.getProfile(USER_ID))
        .thenReturn(new AccountProfile(false, null, AccountTier.BASIC));
    when(dailyUsageService.currentTotal(USER_ID)).thenReturn(new BigDecimal("4900.00"));

    assertThatCode(() -> handler.validate(context("100.00"))).doesNotThrowAnyException();
  }

  @Test
  @DisplayName("BASIC accounts exceeding the 5,000.00 EGP daily limit are rejected")
  void shouldRejectBasicAccountAboveDailyLimit() {
    when(accountProfilePort.getProfile(USER_ID))
        .thenReturn(new AccountProfile(false, null, AccountTier.BASIC));
    when(dailyUsageService.currentTotal(USER_ID)).thenReturn(new BigDecimal("4900.00"));

    assertThatThrownBy(() -> handler.validate(context("100.01")))
        .isInstanceOfSatisfying(
            PaymentRejectedException.class,
            ex -> {
              assertThat(ex.getCode()).isEqualTo("DAILY_LIMIT_EXCEEDED");
              assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            });
  }

  @Test
  @DisplayName("VERIFIED accounts may reach exactly the 30,000.00 EGP daily limit")
  void shouldAllowVerifiedAccountAtDailyLimit() {
    when(accountProfilePort.getProfile(USER_ID))
        .thenReturn(new AccountProfile(false, null, AccountTier.VERIFIED));
    when(dailyUsageService.currentTotal(USER_ID)).thenReturn(new BigDecimal("29900.00"));

    assertThatCode(() -> handler.validate(context("100.00"))).doesNotThrowAnyException();
  }

  @Test
  @DisplayName("VERIFIED accounts exceeding the 30,000.00 EGP daily limit are rejected")
  void shouldRejectVerifiedAccountAboveDailyLimit() {
    when(accountProfilePort.getProfile(USER_ID))
        .thenReturn(new AccountProfile(false, null, AccountTier.VERIFIED));
    when(dailyUsageService.currentTotal(USER_ID)).thenReturn(new BigDecimal("29900.00"));

    assertThatThrownBy(() -> handler.validate(context("100.01")))
        .isInstanceOfSatisfying(
            PaymentRejectedException.class,
            ex -> assertThat(ex.getCode()).isEqualTo("DAILY_LIMIT_EXCEEDED"));
  }

  @Test
  @DisplayName("An unavailable account tier defaults to the BASIC 5,000.00 EGP limit")
  void shouldDefaultToBasicTier() {
    when(accountProfilePort.getProfile(USER_ID)).thenReturn(null);
    when(dailyUsageService.currentTotal(USER_ID)).thenReturn(new BigDecimal("4950.00"));

    assertThatThrownBy(() -> handler.validate(context("100.00")))
        .isInstanceOfSatisfying(
            PaymentRejectedException.class,
            ex -> assertThat(ex.getCode()).isEqualTo("DAILY_LIMIT_EXCEEDED"));
  }

  private PaymentValidationContext context(String amount) {
    return new PaymentValidationContext(USER_ID, 10, new BigDecimal(amount));
  }
}
