package com.paylink.ledger.repository;

import com.paylink.domain.ledger.SystemAccount;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** Read-only repository for PayLink-owned {@link SystemAccount}s. */
public interface SystemAccountRepository extends Repository<SystemAccount, Integer> {

  Optional<SystemAccount> findByAccountCode(String accountCode);
}
