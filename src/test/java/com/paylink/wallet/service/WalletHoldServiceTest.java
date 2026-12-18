package com.paylink.wallet.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.paylink.audit.dto.AuditLogResponse;
import com.paylink.audit.model.ActorType;
import com.paylink.audit.service.AuditService;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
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
import com.paylink.ledger.service.LedgerService;
import com.paylink.wallet.dto.WalletBalanceResponse;
import com.paylink.wallet.exception.IdempotencyException;
import com.paylink.wallet.exception.InsufficientFundsException;
import com.paylink.wallet.exception.InvalidHoldStateException;
import com.paylink.wallet.repository.WalletHoldRepository;
import com.paylink.wallet.repository.WalletRepository;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WalletHoldServiceTest {

  private WalletRepository walletRepository;
  private WalletHoldRepository walletHoldRepository;
  private LedgerService ledgerService;
  private AuditService auditService;
  private WalletHoldService walletHoldService;

  private UserAccount user;
  private Wallet wallet;

  @BeforeEach
  void setUp() throws Exception {
    walletRepository = mock(WalletRepository.class);
    walletHoldRepository = mock(WalletHoldRepository.class);
    ledgerService = mock(LedgerService.class);
    auditService = mock(AuditService.class);
    walletHoldService =
        new WalletHoldService(walletRepository, walletHoldRepository, ledgerService, auditService);

    LocalDateTime now = LocalDateTime.of(2026, 12, 17, 12, 0);
    user = UserAccount.register("Customer", "01012345678", "hash", AccountRole.CUSTOMER, now);
    setField(user, "id", 1);
    wallet = Wallet.create(user, WalletKind.CUSTOMER, now);
    setField(wallet, "id", 10);

    when(auditService.record(any()))
        .thenAnswer(
            inv ->
                new AuditLogResponse(
                    55,
                    ActorType.SYSTEM,
                    null,
                    "WalletHoldService",
                    "TEST",
                    "WALLET",
                    "10",
                    "reason",
                    null,
                    null,
                    UUID.randomUUID(),
                    Instant.now()));
  }

  @Test
  void reserveHoldRejectsInsufficientFundsWithoutLedgerOrAuditWrites() {
    when(walletRepository.findByUserAccountIdForUpdate(1)).thenReturn(Optional.of(wallet));
    when(ledgerService.getBalances(wallet))
        .thenReturn(
            new WalletBalanceResponse(
                10, "EGP", new BigDecimal("300.00"), BigDecimal.ZERO.setScale(2)));

    assertThrows(
        InsufficientFundsException.class,
        () ->
            walletHoldService.reserveHold(
                UUID.randomUUID(), 1, 100, "PAY-100", new BigDecimal("352.50"), "Bill payment"));

    verify(walletHoldRepository, times(0)).save(any());
    verifyNoInteractions(auditService);
  }

  @Test
  void reserveReleaseAndCaptureLifecycleWorksAtomically() throws Exception {
    UUID holdOp = UUID.randomUUID();
    when(walletRepository.findByUserAccountIdForUpdate(1)).thenReturn(Optional.of(wallet));
    when(walletRepository.findByIdForUpdate(10)).thenReturn(Optional.of(wallet));
    when(ledgerService.getBalances(wallet))
        .thenReturn(
            new WalletBalanceResponse(
                10, "EGP", new BigDecimal("1000.00"), BigDecimal.ZERO.setScale(2)));
    when(walletHoldRepository.save(any()))
        .thenAnswer(
            inv -> {
              WalletHold h = inv.getArgument(0);
              setField(h, "id", 77);
              return h;
            });

    UUID returnedHoldOp =
        walletHoldService.reserveHold(holdOp, 1, 100, "PAY-100", new BigDecimal("352.50"), "Hold");
    assertEquals(holdOp, returnedHoldOp);
    verify(ledgerService).postHold(any(), any(), any(), any(), any(), any(), any());

    WalletHold existingHold =
        WalletHold.reserve(
            wallet, 100, "PAY-100", holdOp, new BigDecimal("352.50"), "Hold", LocalDateTime.now());
    setField(existingHold, "id", 77);
    when(walletHoldRepository.findByPaymentReferenceForUpdate("PAY-100"))
        .thenReturn(Optional.of(existingHold));

    UUID releaseOp = UUID.randomUUID();
    UUID returnedReleaseOp = walletHoldService.releaseHold(releaseOp, "PAY-100", "Biller refused");
    assertEquals(releaseOp, returnedReleaseOp);
    assertEquals(WalletHoldStatus.RELEASED, existingHold.getStatus());

    // Different operation ID must not bypass hold-state validation.
    assertThrows(
        InvalidHoldStateException.class,
        () ->
            walletHoldService.captureHold(
                UUID.randomUUID(),
                "PAY-100",
                new BigDecimal("350.00"),
                new BigDecimal("2.50"),
                null,
                null,
                "Late capture"));
    assertThrows(
        InvalidHoldStateException.class,
        () -> walletHoldService.releaseHold(UUID.randomUUID(), "PAY-100", "Second release"));
  }

  @Test
  void reserveHoldIsIdempotentAndRejectsParameterMismatch() throws Exception {
    UUID holdOp = UUID.randomUUID();
    WalletHold existingHold =
        WalletHold.reserve(
            wallet, 100, "PAY-200", holdOp, new BigDecimal("352.50"), "Hold", LocalDateTime.now());
    setField(existingHold, "id", 88);
    when(walletHoldRepository.findByHoldOperationIdForUpdate(holdOp))
        .thenReturn(Optional.of(existingHold));

    UUID replayed =
        walletHoldService.reserveHold(holdOp, 1, 100, "PAY-200", new BigDecimal("352.50"), "Retry");
    assertEquals(holdOp, replayed);
    verifyNoInteractions(ledgerService, auditService);

    assertThrows(
        IdempotencyException.class,
        () ->
            walletHoldService.reserveHold(
                holdOp, 1, 100, "PAY-200", new BigDecimal("400.00"), "Mismatch"));
    assertThrows(
        IdempotencyException.class,
        () ->
            walletHoldService.reserveHold(
                holdOp, 2, 100, "PAY-200", new BigDecimal("352.50"), "Different user"));
  }

  @Test
  void releaseAndCaptureAreIdempotentAndRejectMismatches() throws Exception {
    UUID holdOp = UUID.randomUUID();
    UUID releaseOp = UUID.randomUUID();
    WalletHold released =
        WalletHold.reserve(
            wallet, 100, "PAY-300", holdOp, new BigDecimal("352.50"), "Hold", LocalDateTime.now());
    released.release(releaseOp, "Refused", LocalDateTime.now());
    when(walletHoldRepository.findByReleaseOperationIdForUpdate(releaseOp))
        .thenReturn(Optional.of(released));

    assertEquals(releaseOp, walletHoldService.releaseHold(releaseOp, "PAY-300", "Retry"));
    verifyNoInteractions(ledgerService, auditService);

    assertThrows(
        IdempotencyException.class,
        () -> walletHoldService.releaseHold(releaseOp, "PAY-OTHER", "Mismatch"));

    UUID captureOp = UUID.randomUUID();
    WalletHold captured =
        WalletHold.reserve(
            wallet,
            101,
            "PAY-301",
            UUID.randomUUID(),
            new BigDecimal("352.50"),
            "Hold",
            LocalDateTime.now());
    captured.capture(captureOp, "Completed", LocalDateTime.now());
    when(walletHoldRepository.findByCaptureOperationIdForUpdate(captureOp))
        .thenReturn(Optional.of(captured));

    SystemAccount billerClearing =
        systemAccount(4, LedgerService.CODE_BILLER_CLEARING, SystemAccountType.BILLER_CLEARING);
    SystemAccount feeIncome =
        systemAccount(3, LedgerService.CODE_FEE_INCOME, SystemAccountType.FEE_INCOME);
    LocalDateTime now = LocalDateTime.now();
    when(ledgerService.findEntriesByOperationId(captureOp))
        .thenReturn(
            List.of(
                LedgerEntry.forSystemAccount(
                    billerClearing,
                    101,
                    captureOp,
                    1,
                    LedgerEntryType.PAYMENT_CAPTURE,
                    LedgerDirection.CREDIT,
                    new BigDecimal("350.00"),
                    "PAY-301",
                    "PAYMENT",
                    "PAY-301",
                    "Capture",
                    now),
                LedgerEntry.forSystemAccount(
                    feeIncome,
                    101,
                    captureOp,
                    1,
                    LedgerEntryType.FEE_INCOME,
                    LedgerDirection.CREDIT,
                    new BigDecimal("2.50"),
                    "PAY-301",
                    "PAYMENT",
                    "PAY-301",
                    "Capture",
                    now)));

    assertEquals(
        captureOp,
        walletHoldService.captureHold(
            captureOp,
            "PAY-301",
            new BigDecimal("350.00"),
            new BigDecimal("2.50"),
            null,
            null,
            "Retry"));
    verify(ledgerService).findEntriesByOperationId(captureOp);
    verifyNoMoreInteractions(ledgerService, auditService);

    assertThrows(
        IdempotencyException.class,
        () ->
            walletHoldService.captureHold(
                captureOp,
                "PAY-301",
                new BigDecimal("340.00"),
                new BigDecimal("12.50"),
                null,
                null,
                "Fee mismatch"));
  }

  @Test
  void nullOperationIdIsRejected() {
    assertThrows(
        IdempotencyException.class,
        () ->
            walletHoldService.reserveHold(null, 1, 100, "PAY-1", new BigDecimal("10.00"), "No op"));
    assertThrows(
        IdempotencyException.class, () -> walletHoldService.releaseHold(null, "PAY-1", "No op"));
    assertThrows(
        IdempotencyException.class,
        () ->
            walletHoldService.captureHold(
                null, "PAY-1", new BigDecimal("10.00"), BigDecimal.ZERO, null, null, "No op"));
  }

  private static SystemAccount systemAccount(int id, String code, SystemAccountType type)
      throws Exception {
    var ctor = SystemAccount.class.getDeclaredConstructor();
    ctor.setAccessible(true);
    SystemAccount account = ctor.newInstance();
    setField(account, "id", id);
    setField(account, "accountCode", code);
    setField(account, "accountType", type);
    setField(account, "currencyCode", "EGP");
    setField(account, "status", SystemAccountStatus.ACTIVE);
    return account;
  }

  private static void setField(Object target, String fieldName, Object value) throws Exception {
    Field f = target.getClass().getDeclaredField(fieldName);
    f.setAccessible(true);
    f.set(target, value);
  }
}
