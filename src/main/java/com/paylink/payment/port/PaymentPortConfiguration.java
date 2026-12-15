package com.paylink.payment.port;

import java.math.BigDecimal;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers placeholder fallback beans when external team modules are not yet wired into the
 * application context. Real {@code WalletPort} and {@code BillerPort} beans automatically take
 * precedence.
 */
@Configuration
public class PaymentPortConfiguration {

  @Bean
  @ConditionalOnMissingBean(WalletPort.class)
  WalletPort fallbackWalletPort() {
    return new WalletPort() {
      @Override
      public HoldFundsResult holdFunds(Integer walletId, Integer paymentId, BigDecimal amount) {
        throw new UnsupportedOperationException(
            "WalletPort bean is not yet provided by the Wallet module.");
      }

      @Override
      public void captureHold(Integer paymentId) {
        throw new UnsupportedOperationException(
            "WalletPort bean is not yet provided by the Wallet module.");
      }

      @Override
      public void releaseHold(Integer paymentId) {
        throw new UnsupportedOperationException(
            "WalletPort bean is not yet provided by the Wallet module.");
      }
    };
  }

  @Bean
  @ConditionalOnMissingBean(BillerPort.class)
  BillerPort fallbackBillerPort() {
    return new BillerPort() {
      @Override
      public BillerInquiryResult inquire(BillerInquiryCommand command) {
        throw new UnsupportedOperationException(
            "BillerPort bean is not yet provided by the Biller Integration module.");
      }

      @Override
      public BillerPaymentResult submitPayment(BillerPaymentCommand command) {
        throw new UnsupportedOperationException(
            "BillerPort bean is not yet provided by the Biller Integration module.");
      }
    };
  }
}
