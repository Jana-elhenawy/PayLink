package com.paylink.biller.catalog.repository;

import com.paylink.biller.catalog.entity.BillerEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BillerRepository extends JpaRepository<BillerEntity, UUID> {

  Optional<BillerEntity> findByBillerCode(String billerCode);

  List<BillerEntity> findByActiveTrueOrderByBillerNameAsc();

  boolean existsByBillerCode(String billerCode);
}
