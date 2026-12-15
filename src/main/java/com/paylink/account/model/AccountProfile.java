package com.paylink.account.model;

import java.time.Instant;

/**
 * Minimal account snapshot required by payment financial controls.
 *
 * <p>Owned by the Account/Administration module; the payment module consumes it through {@code
 * AccountProfilePort}.
 */
public record AccountProfile(boolean blocked, Instant blockedUntil, AccountTier tier) {

  public static AccountProfile active(AccountTier tier) {
    return new AccountProfile(false, null, tier);
  }

  public static AccountProfile activeBasic() {
    return active(AccountTier.BASIC);
  }

  public static AccountProfile blockedProfile() {
    return new AccountProfile(true, null, AccountTier.BASIC);
  }
}
