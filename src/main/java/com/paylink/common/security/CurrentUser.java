package com.paylink.common.security;

import com.paylink.domain.account.AccountRole;
import java.util.Objects;

/** Authenticated caller identity and server-resolved role for the incoming request. */
public record CurrentUser(Integer userId, AccountRole role) {

  public static final String REQUEST_ATTRIBUTE = CurrentUser.class.getName();

  public CurrentUser {
    Objects.requireNonNull(userId, "userId must not be null");
    Objects.requireNonNull(role, "role must not be null");
    if (userId <= 0) {
      throw new IllegalArgumentException("userId must be positive");
    }
  }
}
