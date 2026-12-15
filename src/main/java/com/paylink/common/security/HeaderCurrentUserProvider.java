package com.paylink.common.security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;

/**
 * Temporary header-based {@link CurrentUserProvider} reading only {@code X-Caller-Id} and resolving
 * the caller's {@link com.paylink.domain.account.AccountRole} server-side from {@link
 * CallerAccountRepository}.
 *
 * <p>Client-supplied role headers are never read or trusted. Missing, malformed, non-positive, or
 * unknown caller IDs yield {@link Optional#empty()} so the security interceptor rejects the request
 * with {@code AUTHENTICATION_REQUIRED} (401).
 */
public class HeaderCurrentUserProvider implements CurrentUserProvider {

  public static final String CALLER_ID_HEADER = "X-Caller-Id";

  private final CallerAccountRepository callerAccountRepository;

  public HeaderCurrentUserProvider(CallerAccountRepository callerAccountRepository) {
    this.callerAccountRepository = callerAccountRepository;
  }

  @Override
  public Optional<CurrentUser> getCurrentUser(HttpServletRequest request) {
    if (request == null) {
      return Optional.empty();
    }
    String rawCallerId = request.getHeader(CALLER_ID_HEADER);
    if (rawCallerId == null || rawCallerId.isBlank()) {
      return Optional.empty();
    }
    int callerId;
    try {
      callerId = Integer.parseInt(rawCallerId.trim());
    } catch (NumberFormatException ex) {
      return Optional.empty();
    }
    if (callerId <= 0) {
      return Optional.empty();
    }
    return callerAccountRepository
        .findById(callerId)
        .map(account -> new CurrentUser(account.getId(), account.getAccountRole()));
  }
}
