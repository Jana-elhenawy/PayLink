package com.paylink.payment.fee;

import com.paylink.payment.exception.InvalidPaymentRequestException;
import com.paylink.payment.port.FeeCalculationPort;
import com.paylink.payment.promotion.entity.Promotion;
import com.paylink.payment.promotion.repository.PromotionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

/**
 * Real Part 2 fee engine: applies an active promotion override or delegates to the strategy
 * registered for the resolved biller category.
 */
@Service
public class ServiceFeeCalculationService implements FeeCalculationPort {

  private static final BigDecimal ZERO_FEE = new BigDecimal("0.00");

  private final FeeStrategyRegistry strategyRegistry;
  private final BillerCategoryResolver categoryResolver;
  private final PromotionRepository promotionRepository;
  private final Clock clock;

  public ServiceFeeCalculationService(
      FeeStrategyRegistry strategyRegistry,
      BillerCategoryResolver categoryResolver,
      PromotionRepository promotionRepository,
      Clock clock) {
    this.strategyRegistry = strategyRegistry;
    this.categoryResolver = categoryResolver;
    this.promotionRepository = promotionRepository;
    this.clock = clock;
  }

  @Override
  public BigDecimal calculateFee(String billerCode, String serviceCode, BigDecimal billAmount) {
    if (billAmount == null) {
      throw new InvalidPaymentRequestException("billAmount must not be null");
    }
    if (billAmount.compareTo(BigDecimal.ZERO) <= 0) {
      throw new InvalidPaymentRequestException("billAmount must be greater than zero");
    }

    String normalizedBillerCode = normalize(billerCode);
    Instant now = clock.instant();
    List<Promotion> promotions =
        promotionRepository.findByBillerCodeAndActiveTrue(normalizedBillerCode);
    if (promotions != null
        && promotions.stream().anyMatch(promotion -> promotion.isActiveAt(now))) {
      return ZERO_FEE.setScale(2, RoundingMode.HALF_UP);
    }

    FeeStrategy strategy =
        strategyRegistry.strategyFor(categoryResolver.resolve(billerCode, serviceCode));
    return strategy.calculateFee(billAmount).setScale(2, RoundingMode.HALF_UP);
  }

  private static String normalize(String value) {
    return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
  }
}
