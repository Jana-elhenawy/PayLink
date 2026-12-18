package com.paylink.payment.usage.service;

import com.paylink.payment.usage.entity.DailyUsage;
import com.paylink.payment.usage.repository.DailyUsageRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tracks and reads the user's bill-payment total for the current UTC day. */
@Service
public class DailyUsageService {

  private static final BigDecimal ZERO = new BigDecimal("0.00");

  private final DailyUsageRepository dailyUsageRepository;
  private final Clock clock;

  public DailyUsageService(DailyUsageRepository dailyUsageRepository, Clock clock) {
    this.dailyUsageRepository = dailyUsageRepository;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public BigDecimal currentTotal(Integer userId) {
    return dailyUsageRepository
        .findByUserIdAndUsageDate(userId, LocalDate.now(clock))
        .map(DailyUsage::getTotalBillAmount)
        .orElse(ZERO);
  }

  @Transactional
  public void recordHeld(Integer userId, BigDecimal amount) {
    if (userId == null || amount == null || amount.compareTo(ZERO) <= 0) {
      return;
    }
    LocalDate today = LocalDate.now(clock);
    DailyUsage usage =
        dailyUsageRepository
            .findByUserIdAndUsageDate(userId, today)
            .orElseGet(() -> DailyUsage.create(userId, today, clock.instant()));
    usage.addHeld(amount, clock.instant());
    dailyUsageRepository.save(usage);
  }

  @Transactional
  public void recordReleased(Integer userId, BigDecimal amount) {
    if (userId == null || amount == null || amount.compareTo(ZERO) <= 0) {
      return;
    }
    dailyUsageRepository
        .findByUserIdAndUsageDate(userId, LocalDate.now(clock))
        .ifPresent(
            usage -> {
              usage.release(amount, clock.instant());
              dailyUsageRepository.save(usage);
            });
  }
}
