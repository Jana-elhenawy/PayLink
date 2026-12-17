package com.paylink.account.repository;

import com.paylink.domain.account.UserAccount;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** Persistence boundary for account registration and verification management (US-01, US-02). */
public interface UserAccountRepository extends Repository<UserAccount, Integer> {

  UserAccount save(UserAccount account);

  Optional<UserAccount> findById(Integer id);

  Optional<UserAccount> findByMobileNumber(String mobileNumber);

  boolean existsByMobileNumber(String mobileNumber);
}
