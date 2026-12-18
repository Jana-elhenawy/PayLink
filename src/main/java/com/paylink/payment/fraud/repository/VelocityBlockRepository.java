package com.paylink.payment.fraud.repository;

import com.paylink.payment.fraud.entity.VelocityBlock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence repository for temporary velocity blocks. */
public interface VelocityBlockRepository extends JpaRepository<VelocityBlock, Integer> {

  Optional<VelocityBlock> findFirstByUserIdAndBlockedUntilAfterOrderByBlockedUntilDesc(
      Integer userId, Instant now);
}
