package com.paylink.wallet.repository;

import com.paylink.domain.wallet.WalletHold;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Persistence boundary for {@link WalletHold} reservations, releases, and captures. */
public interface WalletHoldRepository extends Repository<WalletHold, Integer> {

  WalletHold save(WalletHold hold);

  Optional<WalletHold> findByPaymentReference(String paymentReference);

  Optional<WalletHold> findByPaymentId(Integer paymentId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT h FROM WalletHold h WHERE h.paymentReference = :paymentReference")
  Optional<WalletHold> findByPaymentReferenceForUpdate(
      @Param("paymentReference") String paymentReference);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT h FROM WalletHold h WHERE h.paymentId = :paymentId")
  Optional<WalletHold> findByPaymentIdForUpdate(@Param("paymentId") Integer paymentId);
}
