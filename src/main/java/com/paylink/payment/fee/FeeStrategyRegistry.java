package com.paylink.payment.fee;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Resolves the registered fee strategy for a biller category. */
@Component
public class FeeStrategyRegistry {

  private final Map<BillerCategory, FeeStrategy> strategies = new EnumMap<>(BillerCategory.class);

  public FeeStrategyRegistry(List<FeeStrategy> feeStrategies) {
    for (FeeStrategy strategy : feeStrategies) {
      FeeStrategy previous = strategies.put(strategy.category(), strategy);
      if (previous != null) {
        throw new IllegalStateException(
            "Multiple fee strategies registered for category " + strategy.category());
      }
    }
  }

  public FeeStrategy strategyFor(BillerCategory category) {
    FeeStrategy strategy = strategies.get(category);
    if (strategy == null) {
      throw new IllegalStateException("No fee strategy registered for category " + category);
    }
    return strategy;
  }
}
