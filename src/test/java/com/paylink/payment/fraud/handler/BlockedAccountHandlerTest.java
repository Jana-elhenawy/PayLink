package com.paylink.payment.fraud.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paylink.account.model.AccountProfile;
import com.paylink.account.model.AccountTier;
import com.paylink.account.port.AccountProfilePort;
import com.paylink.payment.exception.PaymentRejectedException;
import com.paylink.payment.fraud.PaymentValidationContext;
import com.paylink.payment.fraud.entity.VelocityBlock;
import com.paylink.payment.fraud.repository.VelocityBlockRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** TDD Red Phase: blocked accounts and active velocity blocks are rejected before wallet holds. */
class BlockedAccountHandlerTest {

  private static final Instant NOW = Instant.parse("2026-05-01T10:00:00Z");
  private static final Integer USER_ID = 1;

  private final AccountProfilePort accountProfilePort = mock(AccountProfilePort.class);
  private final VelocityBlockRepository velocityBlockRepository =
      mock(VelocityBlockRepository.class);
  private BlockedAccountHandler handler;

  @BeforeEach
  void setUp() {
    handler =
        new BlockedAccountHandler(
            accountProfilePort,
            velocityBlockRepository,
            Clock.fixed(NOW, ZoneOffset.UTC));
    lenient()
        .when(
            velocityBlockRepository.findFirstByUserIdAndBlockedUntilAfterOrderByBlockedUntilDesc(
                eq(USER_ID), any(Instant.class)))
        .thenReturn(Optional.empty());
  }

  @Test
  @DisplayName("A blocked account is rejected with 403 ACCOUNT_BLOCKED")
  void shouldRejectBlockedAccount() {
    when(accountProfilePort.getProfile(USER_ID))
        .thenReturn(new AccountProfile(true, null, AccountTier.BASIC));

    assertThatThrownBy(() -> handler.validate(context()))
        .isInstanceOfSatisfying(
            PaymentRejectedException.class,
            ex -> {
              assertThat(ex.getCode()).isEqualTo("ACCOUNT_BLOCKED");
              assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            });
  }

  @Test
  @DisplayName("An account with a future blockedUntil is rejected")
  void shouldRejectAccountWithActiveBlockedUntil() {
    when(accountProfilePort.getProfile(USER_ID))
        .thenReturn(
            new AccountProfile(false, NOW.plusSeconds(600), AccountTier.VERIFIED));

    assertThatThrownBy(() -> handler.validate(context()))
        .isInstanceOfSatisfying(
            PaymentRejectedException.class,
            ex -> assertThat(ex.getCode()).isEqualTo("ACCOUNT_BLOCKED"));
  }

  @Test
  @DisplayName("An expired blockedUntil no longer blocks the account")
  void shouldAllowAccountWithExpiredBlockedUntil() {
    when(accountProfilePort.getProfile(USER_ID))
        .thenReturn(new AccountProfile(false, NOW.minusSeconds(1), AccountTier.BASIC));

    assertThatCode(() -> handler.validate(context())).doesNotThrowAnyException();
  }

  @Test
  @DisplayName("An active temporary velocity block rejects the payment with 403")
  void shouldRejectActiveVelocityBlock() {
    when(accountProfilePort.getProfile(USER_ID))
        .thenReturn(new AccountProfile(false, null, AccountTier.BASIC));
    when(
            velocityBlockRepository.findFirstByUserIdAndBlockedUntilAfterOrderByBlockedUntilDesc(
                eq(USER_ID), any(Instant.class)))
        .thenReturn(
            Optional.of(
                VelocityBlock.create(USER_ID, NOW.plusSeconds(600), "VELOCITY_LIMIT_EXCEEDED", NOW)));

    assertThatThrownBy(() -> handler.validate(context()))
        .isInstanceOfSatisfying(
            PaymentRejectedException.class,
            ex -> {
              assertThat(ex.getCode()).isEqualTo("ACCOUNT_BLOCKED");
              assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            });
  }

  @Test
  @DisplayName("A clean account with no velocity block passes")
  void shouldAllowCleanAccount() {
    when(accountProfilePort.getProfile(USER_ID))
        .thenReturn(new AccountProfile(false, null, AccountTier.BASIC));

    assertThatCode(() -> handler.validate(context())).doesNotThrowAnyException();
  }

  private PaymentValidationContext context() {
    return new PaymentValidationContext(USER_ID, 10, new BigDecimal("100.00"));
  }
}
