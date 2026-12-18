package com.paylink.payment.usage.repository;

import com.paylink.payment.usage.entity.DailyUsage;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence repository for daily payment usage. */
public interface DailyUsageRepository extends JpaRepository<DailyUsage, Integer> {

  Optional<DailyUsage> findByUserIdAndUsageDate(Integer userId, LocalDate usageDate);
}
