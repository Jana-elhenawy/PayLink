package com.paylink.common.security;

import com.paylink.domain.account.UserAccount;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/**
 * Read-only repository for resolving caller identity and {@link
 * com.paylink.domain.account.AccountRole} from {@code dbo.user_accounts}.
 */
public interface CallerAccountRepository extends Repository<UserAccount, Integer> {

  Optional<UserAccount> findById(Integer id);
}
