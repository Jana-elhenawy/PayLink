package com.paylink.reconciliation.repository;

import com.paylink.reconciliation.entity.ReconciliationRun;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence repository for {@link ReconciliationRun} aggregates. */
public interface ReconciliationRunRepository extends JpaRepository<ReconciliationRun, Integer> {}
