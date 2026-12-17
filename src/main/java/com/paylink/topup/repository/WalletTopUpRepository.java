package com.paylink.topup.repository;

import com.paylink.topup.model.WalletTopUp;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** Persistence boundary for {@link WalletTopUp} idempotency and history. */
public interface WalletTopUpRepository extends Repository<WalletTopUp, Integer> {

  WalletTopUp save(WalletTopUp topUp);

  Optional<WalletTopUp> findByInitiatedByIdAndIdempotencyKey(
      Integer initiatedByUserId, String idempotencyKey);
}
