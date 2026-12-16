package com.paylink.common.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Spring MVC interceptor enforcing {@link RequireRole} on controller methods and classes.
 *
 * <p>Resolves the caller via {@link CurrentUserProvider}. Missing or invalid credentials raise
 * {@link AuthenticationRequiredException} (401); insufficient role raises {@link
 * AccessDeniedException} (403) and logs the denial without recording credentials or secrets.
 */
public class RoleAuthorizationInterceptor implements HandlerInterceptor {

  private static final Logger log = LoggerFactory.getLogger(RoleAuthorizationInterceptor.class);

  private final CurrentUserProvider currentUserProvider;

  public RoleAuthorizationInterceptor(CurrentUserProvider currentUserProvider) {
    this.currentUserProvider = currentUserProvider;
  }

  @Override
  public boolean preHandle(
      HttpServletRequest request, HttpServletResponse response, Object handler) {
    if (!(handler instanceof HandlerMethod handlerMethod)) {
      return true;
    }

    RequireRole requireRole = handlerMethod.getMethodAnnotation(RequireRole.class);
    if (requireRole == null) {
      requireRole = AnnotationUtils.findAnnotation(handlerMethod.getBeanType(), RequireRole.class);
    }
    if (requireRole == null) {
      return true;
    }

    CurrentUser currentUser =
        currentUserProvider
            .getCurrentUser(request)
            .orElseThrow(
                () ->
                    new AuthenticationRequiredException(
                        "Authentication is required to access this resource"));

    boolean allowed = Arrays.asList(requireRole.value()).contains(currentUser.role());
    if (!allowed) {
      log.warn(
          "Access denied: userId={}, role={}, method={}, path={}, code=ACCESS_DENIED",
          currentUser.userId(),
          currentUser.role(),
          request.getMethod(),
          request.getRequestURI());
      throw new AccessDeniedException(
          "Role " + currentUser.role() + " is not permitted to perform this operation");
    }

    request.setAttribute(CurrentUser.REQUEST_ATTRIBUTE, currentUser);
    return true;
  }
}
