package com.paylink.admin.port;

import org.springframework.context.annotation.Fallback;
import org.springframework.stereotype.Component;

/**
 * Fallback {@link VelocityBlockClearPort} when Mazen's {@code VelocityBlockRepository} is not
 * present on the branch.
 */
@Component
@Fallback
public class NoOpVelocityBlockClearAdapter implements VelocityBlockClearPort {

  @Override
  public void clearActiveVelocityBlock(Integer userId) {
    // No-op until payment fraud VelocityBlockRepository adapter is wired.
  }
}
