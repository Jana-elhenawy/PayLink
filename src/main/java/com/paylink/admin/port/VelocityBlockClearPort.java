package com.paylink.admin.port;

/** Port for clearing any active velocity fraud block when support unblocks an account (AC-21.2). */
public interface VelocityBlockClearPort {

  void clearActiveVelocityBlock(Integer userId);
}
