package com.paylink.payment.promotion.repository;

import com.paylink.payment.promotion.entity.Promotion;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence repository for biller promotions. */
public interface PromotionRepository extends JpaRepository<Promotion, Integer> {

  List<Promotion> findByBillerCodeAndActiveTrue(String billerCode);
}
