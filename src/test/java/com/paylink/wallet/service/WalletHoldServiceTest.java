package com.paylink.wallet.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.audit.dto.AuditLogResponse;
import com.paylink.audit.model.ActorType;
import com.paylink.audit.service.AuditService;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import com.paylink.domain.wallet.Wallet;
import com.paylink.domain.wallet.WalletHold;
import com.paylink.domain.wallet.WalletHoldStatus;
import com.paylink.domain.wallet.WalletKind;
import com.paylink.ledger.service.LedgerService;
import com.paylink.wallet.dto.WalletBalanceResponse;
import com.paylink.wallet.exception.InsufficientFundsException;
import com.paylink.wallet.exception.InvalidHoldStateException;
import com.paylink.wallet.repository.WalletHoldRepository;
import com.paylink.wallet.repository.WalletRepository;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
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
    UserAccount user =
        UserAccount.register("Customer", "01012345678", "hash", AccountRole.CUSTOMER, now);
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
                1, 100, "PAY-100", new BigDecimal("352.50"), "Bill payment"));

    verifyNoInteractions(walletHoldRepository);
    verifyNoInteractions(auditService);
  }

  @Test
  void reserveReleaseAndCaptureLifecycleWorksAtomically() throws Exception {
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

    UUID holdOp =
        walletHoldService.reserveHold(1, 100, "PAY-100", new BigDecimal("352.50"), "Hold");
    assertNotNull(holdOp);
    verify(ledgerService).postHold(any(), any(), any(), any(), any(), any(), any());

    WalletHold existingHold =
        WalletHold.reserve(
            wallet, 100, "PAY-100", holdOp, new BigDecimal("352.50"), "Hold", LocalDateTime.now());
    setField(existingHold, "id", 77);
    when(walletHoldRepository.findByPaymentReferenceForUpdate("PAY-100"))
        .thenReturn(Optional.of(existingHold));

    UUID releaseOp = walletHoldService.releaseHold("PAY-100", "Biller refused");
    assertNotNull(releaseOp);
    assertEquals(WalletHoldStatus.RELEASED, existingHold.getStatus());

    assertThrows(
        InvalidHoldStateException.class,
        () ->
            walletHoldService.captureHold(
                "PAY-100",
                new BigDecimal("350.00"),
                new BigDecimal("2.50"),
                null,
                null,
                "Late capture"));
  }

  private static void setField(Object target, String fieldName, Object value) throws Exception {
    Field f = target.getClass().getDeclaredField(fieldName);
    f.setAccessible(true);
    f.set(target, value);
  }
}
