package com.paylink.support.repository;

import com.paylink.domain.ledger.LedgerEntry;
import java.util.List;
import org.springframework.data.repository.Repository;

/** Read-only repository for querying linked {@link LedgerEntry} records by payment reference. */
public interface SupportLedgerRepository extends Repository<LedgerEntry, Integer> {

  List<LedgerEntry> findByPaymentReferenceOrderByCreatedAtAscIdAsc(String paymentReference);
}
