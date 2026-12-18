package com.paylink.biller.catalog.repository;

import com.paylink.biller.catalog.entity.BillerServiceEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BillerServiceRepository extends JpaRepository<BillerServiceEntity, UUID> {

  Optional<BillerServiceEntity> findByBillerBillerCodeAndServiceCode(
      String billerCode, String serviceCode);

  List<BillerServiceEntity> findByBillerBillerCodeAndActiveTrueOrderByServiceNameAsc(
      String billerCode);

  boolean existsByBillerBillerCodeAndServiceName(String billerCode, String serviceName);

  boolean existsByBillerBillerCodeAndServiceCode(String billerCode, String serviceCode);
}
