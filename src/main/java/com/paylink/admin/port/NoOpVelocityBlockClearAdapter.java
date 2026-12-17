package com.paylink.admin.port;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fallback {@link VelocityBlockClearPort} when Mazen's {@code VelocityBlockRepository} is not
 * present on the branch. Registered via {@link com.paylink.admin.config.AdminConfig}.
 */
public class NoOpVelocityBlockClearAdapter implements VelocityBlockClearPort {

  private static final Logger log = LoggerFactory.getLogger(NoOpVelocityBlockClearAdapter.class);

  @Override
  public void clearActiveVelocityBlock(Integer userId) {
    log.warn(
        "VelocityBlockClearPort fallback active; velocity block not cleared in payment module for userId={}",
        userId);
  }
}
