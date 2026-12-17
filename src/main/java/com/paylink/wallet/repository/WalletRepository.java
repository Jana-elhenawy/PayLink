package com.paylink.wallet.repository;

import com.paylink.domain.wallet.Wallet;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Persistence boundary for {@link Wallet} with pessimistic write locking for concurrent debits. */
public interface WalletRepository extends Repository<Wallet, Integer> {

  Wallet save(Wallet wallet);

  Optional<Wallet> findById(Integer id);

  Optional<Wallet> findByUserAccountId(Integer userAccountId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT w FROM Wallet w WHERE w.id = :walletId")
  Optional<Wallet> findByIdForUpdate(@Param("walletId") Integer walletId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT w FROM Wallet w WHERE w.userAccount.id = :userAccountId")
  Optional<Wallet> findByUserAccountIdForUpdate(@Param("userAccountId") Integer userAccountId);
}
