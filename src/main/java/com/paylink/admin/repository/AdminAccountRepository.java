package com.paylink.admin.repository;

import com.paylink.domain.account.UserAccount;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Persistence boundary for reading and updating block state on {@code dbo.user_accounts} without
 * modifying {@link UserAccount}.
 */
public interface AdminAccountRepository extends Repository<UserAccount, Integer> {

  Optional<UserAccount> findById(Integer userId);

  @Modifying
  @Query(
      """
      UPDATE UserAccount u
      SET u.blocked = true,
          u.blockedReason = :reason,
          u.blockedAt = :blockedAt,
          u.blockedUntil = NULL,
          u.updatedAt = :updatedAt
      WHERE u.id = :userId
      """)
  int blockAccount(
      @Param("userId") Integer userId,
      @Param("reason") String reason,
      @Param("blockedAt") LocalDateTime blockedAt,
      @Param("updatedAt") LocalDateTime updatedAt);

  @Modifying
  @Query(
      """
      UPDATE UserAccount u
      SET u.blocked = false,
          u.blockedReason = NULL,
          u.blockedAt = NULL,
          u.blockedUntil = NULL,
          u.updatedAt = :updatedAt
      WHERE u.id = :userId
      """)
  int unblockAccount(@Param("userId") Integer userId, @Param("updatedAt") LocalDateTime updatedAt);
}
