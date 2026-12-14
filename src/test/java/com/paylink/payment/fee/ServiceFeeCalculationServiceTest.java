package com.paylink.payment.fee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paylink.payment.promotion.entity.Promotion;
import com.paylink.payment.promotion.repository.PromotionRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** TDD Red Phase: service-fee Strategy selection and promotion override rules. */
class ServiceFeeCalculationServiceTest {

  private static final Instant NOW = Instant.parse("2026-05-01T10:00:00Z");

  private final PromotionRepository promotionRepository = mock(PromotionRepository.class);
  private ServiceFeeCalculationService service;

  @BeforeEach
  void setUp() {
    service =
        new ServiceFeeCalculationService(
            new FeeStrategyRegistry(
                List.of(
                    new UtilityFeeStrategy(),
                    new MobileTopUpFeeStrategy(),
                    new InternetFeeStrategy())),
            new BillerCategoryResolver(),
            promotionRepository,
            Clock.fixed(NOW, ZoneOffset.UTC));
    lenient()
        .when(promotionRepository.findByBillerCodeAndActiveTrue(any()))
        .thenReturn(List.of());
  }

  @Test
  @DisplayName("Electricity billers use the fixed 2.50 EGP fee")
  void shouldChargeFixedFeeForElectricity() {
    BigDecimal fee =
        service.calculateFee("ELECTROCO", "ELECTRICITY_BILL", new BigDecimal("350.00"));

    assertThat(fee).isEqualByComparingTo("2.50");
  }

  @Test
  @DisplayName("Water billers use the fixed 2.50 EGP fee")
  void shouldChargeFixedFeeForWater() {
    BigDecimal fee = service.calculateFee("AQUACO", "WATER_BILL", new BigDecimal("120.00"));

    assertThat(fee).isEqualByComparingTo("2.50");
  }

  @Test
  @DisplayName("Mobile top-up uses 1.5% of the bill amount when that exceeds 1.00 EGP")
  void shouldChargePercentageFeeForMobileTopUp() {
    BigDecimal fee = service.calculateFee("TOPUPNET", "MOBILE_TOPUP", new BigDecimal("100.00"));

    assertThat(fee).isEqualByComparingTo("1.50");
  }

  @Test
  @DisplayName("Mobile top-up uses the 1.00 EGP minimum fee for small amounts")
  void shouldApplyMobileMinimumFee() {
    BigDecimal fee = service.calculateFee("TOPUPNET", "MOBILE_TOPUP", new BigDecimal("50.00"));

    assertThat(fee).isEqualByComparingTo("1.00");
  }

  @Test
  @DisplayName("Mobile top-up fee rounds HALF_UP to two decimal places")
  void shouldRoundMobileFeeHalfUp() {
    BigDecimal fee = service.calculateFee("TOPUPNET", "MOBILE_TOPUP", new BigDecimal("123.45"));

    assertThat(fee).isEqualByComparingTo("1.85");
  }

  @Test
  @DisplayName("Internet bills up to 200.00 EGP use the 2.00 EGP tier")
  void shouldChargeLowerInternetTierAtBoundary() {
    BigDecimal fee = service.calculateFee("INTERNETCO", "INTERNET_BILL", new BigDecimal("200.00"));

    assertThat(fee).isEqualByComparingTo("2.00");
  }

  @Test
  @DisplayName("Internet bills above 200.00 EGP use the 4.00 EGP tier")
  void shouldChargeHigherInternetTierAboveBoundary() {
    BigDecimal fee = service.calculateFee("INTERNETCO", "INTERNET_BILL", new BigDecimal("200.01"));

    assertThat(fee).isEqualByComparingTo("4.00");
  }

  @Test
  @DisplayName("An active promotion for the biller overrides the service fee to 0.00 EGP")
  void shouldOverrideFeeWhenPromotionIsActive() {
    when(promotionRepository.findByBillerCodeAndActiveTrue("ELECTROCO"))
        .thenReturn(
            List.of(
                Promotion.create(
                    "ELECTROCO",
                    "Eid promotion",
                    NOW.minusSeconds(3600),
                    NOW.plusSeconds(3600),
                    true)));

    BigDecimal fee =
        service.calculateFee("ELECTROCO", "ELECTRICITY_BILL", new BigDecimal("350.00"));

    assertThat(fee).isEqualByComparingTo("0.00");
  }

  @Test
  @DisplayName("An expired promotion does not override the service fee")
  void shouldNotOverrideFeeWhenPromotionExpired() {
    when(promotionRepository.findByBillerCodeAndActiveTrue("ELECTROCO"))
        .thenReturn(
            List.of(
                Promotion.create(
                    "ELECTROCO",
                    "Expired promotion",
                    NOW.minusSeconds(7200),
                    NOW.minusSeconds(1),
                    true)));

    BigDecimal fee =
        service.calculateFee("ELECTROCO", "ELECTRICITY_BILL", new BigDecimal("350.00"));

    assertThat(fee).isEqualByComparingTo("2.50");
  }

  @Test
  @DisplayName("A future promotion does not override the service fee")
  void shouldNotOverrideFeeWhenPromotionHasNotStarted() {
    when(promotionRepository.findByBillerCodeAndActiveTrue("ELECTROCO"))
        .thenReturn(
            List.of(
                Promotion.create(
                    "ELECTROCO",
                    "Future promotion",
                    NOW.plusSeconds(1),
                    NOW.plusSeconds(3600),
                    true)));

    BigDecimal fee =
        service.calculateFee("ELECTROCO", "ELECTRICITY_BILL", new BigDecimal("350.00"));

    assertThat(fee).isEqualByComparingTo("2.50");
  }

  @Test
  @DisplayName("An inactive promotion does not override the service fee")
  void shouldNotOverrideFeeWhenPromotionIsInactive() {
    when(promotionRepository.findByBillerCodeAndActiveTrue("ELECTROCO"))
        .thenReturn(
            List.of(
                Promotion.create(
                    "ELECTROCO",
                    "Disabled promotion",
                    NOW.minusSeconds(3600),
                    NOW.plusSeconds(3600),
                    false)));

    BigDecimal fee =
        service.calculateFee("ELECTROCO", "ELECTRICITY_BILL", new BigDecimal("350.00"));

    assertThat(fee).isEqualByComparingTo("2.50");
  }
}
