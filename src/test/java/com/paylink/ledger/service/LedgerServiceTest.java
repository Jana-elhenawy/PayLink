package com.paylink.ledger.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import com.paylink.domain.ledger.LedgerDirection;
import com.paylink.domain.ledger.LedgerEntry;
import com.paylink.domain.ledger.SystemAccount;
import com.paylink.domain.ledger.SystemAccountStatus;
import com.paylink.domain.ledger.SystemAccountType;
import com.paylink.domain.wallet.Wallet;
import com.paylink.domain.wallet.WalletKind;
import com.paylink.ledger.repository.LedgerEntryRepository;
import com.paylink.ledger.repository.SystemAccountRepository;
import com.paylink.wallet.dto.WalletBalanceResponse;
import com.paylink.wallet.exception.InvalidAmountException;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class LedgerServiceTest {

  private LedgerEntryRepository ledgerEntryRepository;
  private SystemAccountRepository systemAccountRepository;
  private LedgerService ledgerService;

  private Wallet customerWallet;
  private Wallet agentWallet;

  @BeforeEach
  void setUp() throws Exception {
    ledgerEntryRepository = mock(LedgerEntryRepository.class);
    systemAccountRepository = mock(SystemAccountRepository.class);
    ledgerService = new LedgerService(ledgerEntryRepository, systemAccountRepository);

    LocalDateTime now = LocalDateTime.of(2026, 12, 17, 12, 0);
    UserAccount customer =
        UserAccount.register("Customer One", "01012345678", "hash", AccountRole.CUSTOMER, now);
    customerWallet = Wallet.create(customer, WalletKind.CUSTOMER, now);
    setField(customerWallet, "id", 10);

    UserAccount agent =
        UserAccount.register("Agent One", "01099998888", "hash", AccountRole.AGENT, now);
    agentWallet = Wallet.create(agent, WalletKind.AGENT, now);
    setField(agentWallet, "id", 20);

    SystemAccount paylinkClearing =
        systemAccount(1, LedgerService.CODE_PAYLINK_CLEARING, SystemAccountType.PAYLINK_CLEARING);
    SystemAccount holdClearing =
        systemAccount(
            2, LedgerService.CODE_PAYLINK_HOLD_CLEARING, SystemAccountType.PAYLINK_CLEARING);
    SystemAccount feeIncome =
        systemAccount(3, LedgerService.CODE_FEE_INCOME, SystemAccountType.FEE_INCOME);
    SystemAccount billerClearing =
        systemAccount(4, LedgerService.CODE_BILLER_CLEARING, SystemAccountType.BILLER_CLEARING);

    when(systemAccountRepository.findByAccountCode(LedgerService.CODE_PAYLINK_CLEARING))
        .thenReturn(Optional.of(paylinkClearing));
    when(systemAccountRepository.findByAccountCode(LedgerService.CODE_PAYLINK_HOLD_CLEARING))
        .thenReturn(Optional.of(holdClearing));
    when(systemAccountRepository.findByAccountCode(LedgerService.CODE_BILLER_CLEARING))
        .thenReturn(Optional.of(billerClearing));
    when(systemAccountRepository.findByAccountCode(LedgerService.CODE_FEE_INCOME))
        .thenReturn(Optional.of(feeIncome));
    when(ledgerEntryRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
  }

  @Test
  void getBalancesDerivesAvailableAndHeldWithoutDoubleCounting() {
    when(ledgerEntryRepository.computeAvailableBalance(10)).thenReturn(new BigDecimal("647.50"));
    when(ledgerEntryRepository.computeUnreleasedHoldBalance(10))
        .thenReturn(new BigDecimal("705.00"));
    when(ledgerEntryRepository.computeCapturedHoldAmountForWallet(
            10, LedgerService.CODE_PAYLINK_HOLD_CLEARING))
        .thenReturn(new BigDecimal("352.50"));

    WalletBalanceResponse response = ledgerService.getBalances(customerWallet);

    assertEquals(new BigDecimal("647.50"), response.availableBalance());
    assertEquals(new BigDecimal("352.50"), response.heldBalance());
  }

  @Test
  @SuppressWarnings("unchecked")
  void postCardTopUpHoldReleaseAndCaptureAllNetToZero() {
    UUID op1 = UUID.randomUUID();
    ledgerService.postCardTopUp(customerWallet, new BigDecimal("500.00"), op1, 1, 10, "Top up");

    UUID op2 = UUID.randomUUID();
    ledgerService.postHold(
        customerWallet, 101, "PAY-101", new BigDecimal("352.50"), op2, 2, "Hold");

    UUID op3 = UUID.randomUUID();
    ledgerService.postHoldRelease(
        customerWallet, 101, "PAY-101", new BigDecimal("352.50"), op3, 3, "Release");

    UUID op4 = UUID.randomUUID();
    ledgerService.postHoldCapture(
        102,
        "PAY-102",
        new BigDecimal("352.50"),
        new BigDecimal("350.00"),
        new BigDecimal("2.50"),
        agentWallet,
        new BigDecimal("1.00"),
        op4,
        4,
        "Capture");

    ArgumentCaptor<List<LedgerEntry>> captor = ArgumentCaptor.forClass(List.class);
    verify(ledgerEntryRepository, org.mockito.Mockito.times(4)).saveAll(captor.capture());

    for (List<LedgerEntry> batch : captor.getAllValues()) {
      BigDecimal net =
          batch.stream()
              .map(
                  e ->
                      e.getDirection() == LedgerDirection.CREDIT
                          ? e.getAmount()
                          : e.getAmount().negate())
              .reduce(BigDecimal.ZERO, BigDecimal::add);
      assertEquals(0, net.compareTo(BigDecimal.ZERO));
    }
  }

  @Test
  void normalizePositiveAmountRejectsZeroNegativeAndMoreThanTwoDecimals() {
    assertThrows(
        InvalidAmountException.class,
        () -> LedgerService.normalizePositiveAmount(BigDecimal.ZERO, "amount"));
    assertThrows(
        InvalidAmountException.class,
        () -> LedgerService.normalizePositiveAmount(new BigDecimal("-5.00"), "amount"));
    assertThrows(
        InvalidAmountException.class,
        () -> LedgerService.normalizePositiveAmount(new BigDecimal("10.123"), "amount"));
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
