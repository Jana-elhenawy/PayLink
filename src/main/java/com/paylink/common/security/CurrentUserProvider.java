package com.paylink.common.security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;

/**
 * Port for resolving the authenticated caller from an incoming HTTP request.
 *
 * <p>Currently backed by {@link HeaderCurrentUserProvider} and designed to be swapped for a
 * token/session-based implementation without changing controllers or services.
 */
public interface CurrentUserProvider {

  Optional<CurrentUser> getCurrentUser(HttpServletRequest request);
}
