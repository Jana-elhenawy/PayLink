package com.paylink.wallet.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import com.paylink.domain.wallet.Wallet;
import com.paylink.domain.wallet.WalletKind;
import com.paylink.payment.exception.PaymentNotFoundException;
import com.paylink.payment.model.Payment;
import com.paylink.payment.port.WalletPort.HoldFundsResult;
import com.paylink.payment.repository.PaymentRepository;
import com.paylink.wallet.exception.InsufficientFundsException;
import com.paylink.wallet.port.WalletOperationsPort;
import com.paylink.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class WalletPortAdapterTest {

  private WalletOperationsPort walletOperationsPort;
  private WalletRepository walletRepository;
  private PaymentRepository paymentRepository;
  private WalletPortAdapter adapter;

  @BeforeEach
  void setUp() {
    walletOperationsPort = mock(WalletOperationsPort.class);
    walletRepository = mock(WalletRepository.class);
    paymentRepository = mock(PaymentRepository.class);
    adapter = new WalletPortAdapter(walletOperationsPort, walletRepository, paymentRepository);
  }

  @Test
  void holdFundsDelegatesToWalletOperationsPortWithDeterministicOperationId() {
    Wallet wallet = createWallet(10, 5);
    Payment payment = createPayment(101, "PAY-101", 5, 10, "100.00", "2.50", null, null);
    when(walletRepository.findById(10)).thenReturn(Optional.of(wallet));
    when(paymentRepository.findById(101)).thenReturn(Optional.of(payment));

    UUID expectedOpId = WalletPortAdapter.operationId("HOLD", 101);
    when(walletOperationsPort.reserveHold(
            eq(expectedOpId), eq(5), eq(101), eq("PAY-101"), eq(new BigDecimal("102.50")), any()))
        .thenReturn(expectedOpId);

    HoldFundsResult result = adapter.holdFunds(10, 101, new BigDecimal("102.50"));

    assertTrue(result.success());
    assertEquals(expectedOpId.toString(), result.holdReference());
    assertNull(result.failureReasonCode());
  }

  @Test
  void holdFundsReturnsFailureResultOnInsufficientFunds() {
    Wallet wallet = createWallet(10, 5);
    Payment payment = createPayment(102, "PAY-102", 5, 10, "100.00", "2.50", null, null);
    when(walletRepository.findById(10)).thenReturn(Optional.of(wallet));
    when(paymentRepository.findById(102)).thenReturn(Optional.of(payment));
    when(walletOperationsPort.reserveHold(any(), any(), any(), any(), any(), any()))
        .thenThrow(InsufficientFundsException.wallet());

    HoldFundsResult result = adapter.holdFunds(10, 102, new BigDecimal("102.50"));

    assertFalse(result.success());
    assertEquals("INSUFFICIENT_FUNDS", result.failureReasonCode());
  }

  @Test
  void holdFundsReturnsWalletNotFoundWhenMissing() {
    when(walletRepository.findById(999)).thenReturn(Optional.empty());

    HoldFundsResult result = adapter.holdFunds(999, 103, new BigDecimal("50.00"));

    assertFalse(result.success());
    assertEquals("WALLET_NOT_FOUND", result.failureReasonCode());
    verifyNoInteractions(walletOperationsPort);
  }

  @Test
  void captureHoldComputes40PercentAgentCommissionWhenAgentPresent() {
    Payment payment = createPayment(201, "PAY-201", 5, 10, "200.00", "2.50", 77, 88);
    when(paymentRepository.findById(201)).thenReturn(Optional.of(payment));

    adapter.captureHold(201);

    verify(walletOperationsPort)
        .captureHold(
            eq(WalletPortAdapter.operationId("CAPTURE", 201)),
            eq("PAY-201"),
            eq(new BigDecimal("200.00")),
            eq(new BigDecimal("2.50")),
            eq(77),
            eq(new BigDecimal("1.00")),
            eq("Capture for payment PAY-201"));
  }

  @Test
  void releaseHoldDelegatesWithDeterministicOperationId() {
    Payment payment = createPayment(301, "PAY-301", 5, 10, "100.00", "2.50", null, null);
    when(paymentRepository.findById(301)).thenReturn(Optional.of(payment));

    adapter.releaseHold(301);

    verify(walletOperationsPort)
        .releaseHold(
            eq(WalletPortAdapter.operationId("RELEASE", 301)),
            eq("PAY-301"),
            eq("Release hold for payment PAY-301"));
  }

  @Test
  void captureHoldThrowsWhenPaymentNotFound() {
    when(paymentRepository.findById(404)).thenReturn(Optional.empty());
    assertThrows(PaymentNotFoundException.class, () -> adapter.captureHold(404));
  }

  private static Wallet createWallet(Integer walletId, Integer userId) {
    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
    UserAccount user =
        UserAccount.register("Test User", "01012345678", "hash", AccountRole.CUSTOMER, now);
    ReflectionTestUtils.setField(user, "id", userId);
    Wallet wallet = Wallet.create(user, WalletKind.CUSTOMER, now);
    ReflectionTestUtils.setField(wallet, "id", walletId);
    return wallet;
  }

  private static Payment createPayment(
      Integer paymentId,
      String reference,
      Integer userId,
      Integer walletId,
      String bill,
      String fee,
      Integer agentId,
      Integer agentWalletId) {
    Payment payment =
        Payment.initiate(
            reference,
            "idem-" + paymentId,
            "hash-" + paymentId,
            userId,
            walletId,
            "ELECTROCO",
            "ELECTRICITY",
            "123456",
            new BigDecimal(bill),
            new BigDecimal(fee),
            agentId,
            agentWalletId);
    ReflectionTestUtils.setField(payment, "id", paymentId);
    return payment;
  }
}
