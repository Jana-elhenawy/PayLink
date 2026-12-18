package com.paylink.ledger.repository;

import com.paylink.domain.ledger.LedgerEntry;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Append-only repository for {@link LedgerEntry} (AC-05.3). Exposes no update or delete methods.
 */
public interface LedgerEntryRepository extends Repository<LedgerEntry, Integer> {

  LedgerEntry save(LedgerEntry entry);

  List<LedgerEntry> saveAll(Iterable<LedgerEntry> entries);

  Page<LedgerEntry> findByWalletIdOrderByCreatedAtDescIdDesc(Integer walletId, Pageable pageable);

  List<LedgerEntry> findByOperationId(UUID operationId);

  @Query(
      """
      SELECT COALESCE(
          SUM(CASE WHEN e.direction = com.paylink.domain.ledger.LedgerDirection.CREDIT
                   THEN e.amount ELSE -e.amount END),
          0)
      FROM LedgerEntry e
      WHERE e.wallet.id = :walletId
      """)
  BigDecimal computeAvailableBalance(@Param("walletId") Integer walletId);

  @Query(
      """
      SELECT COALESCE(
          SUM(CASE WHEN e.entryType = com.paylink.domain.ledger.LedgerEntryType.HOLD
                   THEN e.amount
                   WHEN e.entryType = com.paylink.domain.ledger.LedgerEntryType.HOLD_RELEASE
                   THEN -e.amount
                   ELSE 0 END),
          0)
      FROM LedgerEntry e
      WHERE e.wallet.id = :walletId
      """)
  BigDecimal computeUnreleasedHoldBalance(@Param("walletId") Integer walletId);

  @Query(
      """
      SELECT COALESCE(SUM(c.amount), 0)
      FROM LedgerEntry c
      WHERE c.systemAccount.accountCode = :holdClearingCode
        AND c.entryType = com.paylink.domain.ledger.LedgerEntryType.PAYMENT_CAPTURE
        AND c.direction = com.paylink.domain.ledger.LedgerDirection.DEBIT
        AND EXISTS (
            SELECT 1 FROM LedgerEntry h
            WHERE h.wallet.id = :walletId
              AND h.entryType = com.paylink.domain.ledger.LedgerEntryType.HOLD
              AND ((h.paymentReference IS NOT NULL AND h.paymentReference = c.paymentReference)
                   OR (h.paymentId IS NOT NULL AND h.paymentId = c.paymentId))
        )
      """)
  BigDecimal computeCapturedHoldAmountForWallet(
      @Param("walletId") Integer walletId, @Param("holdClearingCode") String holdClearingCode);
}
