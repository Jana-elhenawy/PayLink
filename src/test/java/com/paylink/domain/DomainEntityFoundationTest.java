package com.paylink.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import com.paylink.domain.account.VerificationLevel;
import com.paylink.domain.ledger.LedgerDirection;
import com.paylink.domain.ledger.LedgerEntry;
import com.paylink.domain.ledger.LedgerEntryType;
import com.paylink.domain.ledger.SystemAccount;
import com.paylink.domain.ledger.SystemAccountStatus;
import com.paylink.domain.ledger.SystemAccountType;
import com.paylink.domain.wallet.Wallet;
import com.paylink.domain.wallet.WalletHold;
import com.paylink.domain.wallet.WalletHoldStatus;
import com.paylink.domain.wallet.WalletKind;
import com.paylink.domain.wallet.WalletStatus;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DomainEntityFoundationTest {

  @Test
  void userAccountWalletAndSystemAccountFactoriesPopulateRequiredFieldsAndTimestamps() {
    LocalDateTime now = LocalDateTime.of(2026, 12, 17, 14, 0);
    UserAccount account =
        UserAccount.register("Ali Hassan", "01012345678", "hashed", AccountRole.CUSTOMER, now);
    assertEquals(VerificationLevel.BASIC, account.getVerificationLevel());
    assertFalse(account.isBlocked());
    assertEquals(now, account.getCreatedAt());
    assertEquals(now, account.getUpdatedAt());

    LocalDateTime later = now.plusMinutes(5);
    account.upgradeToVerified(later);
    assertEquals(VerificationLevel.VERIFIED, account.getVerificationLevel());
    assertEquals(later, account.getUpdatedAt());

    Wallet wallet = Wallet.create(account, WalletKind.CUSTOMER, now);
    assertEquals("EGP", wallet.getCurrencyCode());
    assertEquals(WalletStatus.ACTIVE, wallet.getStatus());
    assertEquals(now, wallet.getCreatedAt());
    assertEquals(now, wallet.getUpdatedAt());

    SystemAccount sys =
        SystemAccount.create("FEE_INCOME", "PayLink Fee Income", SystemAccountType.FEE_INCOME, now);
    assertEquals("EGP", sys.getCurrencyCode());
    assertEquals(SystemAccountStatus.ACTIVE, sys.getStatus());
    assertEquals(now, sys.getCreatedAt());
    assertEquals(now, sys.getUpdatedAt());
  }

  @Test
  void walletHoldSupportsReserveReleaseAndCaptureAndRejectsInvalidTransitions() {
    LocalDateTime t0 = LocalDateTime.of(2026, 12, 17, 14, 0);
    UserAccount account =
        UserAccount.register("Ali Hassan", "01012345678", "hashed", AccountRole.CUSTOMER, t0);
    Wallet wallet = Wallet.create(account, WalletKind.CUSTOMER, t0);

    UUID holdOp = UUID.randomUUID();
    WalletHold hold =
        WalletHold.reserve(wallet, 10, "PAY-1", holdOp, new BigDecimal("352.50"), "Reserve", t0);
    assertEquals(WalletHoldStatus.HELD, hold.getStatus());
    assertEquals(holdOp, hold.getHoldOperationId());
    assertEquals(t0, hold.getHeldAt());
    assertNull(hold.getReleasedAt());
    assertNull(hold.getCapturedAt());

    UUID releaseOp = UUID.randomUUID();
    LocalDateTime t1 = t0.plusSeconds(10);
    hold.release(releaseOp, "Biller refused", t1);
    assertEquals(WalletHoldStatus.RELEASED, hold.getStatus());
    assertEquals(releaseOp, hold.getReleaseOperationId());
    assertEquals(t1, hold.getReleasedAt());

    assertThrows(
        IllegalStateException.class,
        () -> hold.capture(UUID.randomUUID(), "Cannot capture released hold", t1.plusSeconds(1)));

    WalletHold hold2 =
        WalletHold.reserve(
            wallet, 11, "PAY-2", UUID.randomUUID(), new BigDecimal("100.00"), "Reserve 2", t0);
    UUID captureOp = UUID.randomUUID();
    hold2.capture(captureOp, "Completed", t1);
    assertEquals(WalletHoldStatus.CAPTURED, hold2.getStatus());
    assertEquals(captureOp, hold2.getCaptureOperationId());
    assertEquals(t1, hold2.getCapturedAt());

    assertThrows(
        IllegalStateException.class,
        () -> hold2.release(UUID.randomUUID(), "Cannot release captured hold", t1.plusSeconds(1)));
  }

  @Test
  void ledgerEntryEnforcesOwnerXorAndJpaImmutabilityCallbacks() throws Exception {
    LocalDateTime now = LocalDateTime.of(2026, 12, 17, 14, 0);
    UserAccount account =
        UserAccount.register("Ali Hassan", "01012345678", "hashed", AccountRole.CUSTOMER, now);
    Wallet wallet = Wallet.create(account, WalletKind.CUSTOMER, now);
    SystemAccount sys =
        SystemAccount.create(
            "PAYLINK_CLEARING", "PayLink Clearing", SystemAccountType.PAYLINK_CLEARING, now);

    LedgerEntry walletEntry =
        LedgerEntry.forWallet(
            wallet,
            null,
            UUID.randomUUID(),
            1,
            LedgerEntryType.TOP_UP,
            LedgerDirection.CREDIT,
            new BigDecimal("100.00"),
            null,
            "TOP_UP",
            "1",
            "Top up",
            now);
    assertNotNull(walletEntry.getOperationId());
    assertNull(walletEntry.getSystemAccount());

    LedgerEntry sysEntry =
        LedgerEntry.forSystemAccount(
            sys,
            null,
            walletEntry.getOperationId(),
            1,
            LedgerEntryType.TOP_UP,
            LedgerDirection.DEBIT,
            new BigDecimal("100.00"),
            null,
            "TOP_UP",
            "1",
            "Top up",
            now);
    assertNull(sysEntry.getWallet());

    assertThrows(
        IllegalArgumentException.class,
        () ->
            LedgerEntry.forWallet(
                null,
                null,
                UUID.randomUUID(),
                1,
                LedgerEntryType.TOP_UP,
                LedgerDirection.CREDIT,
                new BigDecimal("10.00"),
                null,
                null,
                null,
                null,
                now));

    Method onUpdate = LedgerEntry.class.getDeclaredMethod("onUpdate");
    onUpdate.setAccessible(true);
    var updateEx = assertThrows(Exception.class, () -> onUpdate.invoke(walletEntry));
    assertEquals(IllegalStateException.class, updateEx.getCause().getClass());

    Method onRemove = LedgerEntry.class.getDeclaredMethod("onRemove");
    onRemove.setAccessible(true);
    var removeEx = assertThrows(Exception.class, () -> onRemove.invoke(walletEntry));
    assertEquals(IllegalStateException.class, removeEx.getCause().getClass());
  }
}
