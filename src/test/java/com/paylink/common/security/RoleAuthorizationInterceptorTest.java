package com.paylink.common.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paylink.domain.account.AccountRole;
import java.lang.reflect.Method;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

class RoleAuthorizationInterceptorTest {

  private final CurrentUserProvider currentUserProvider = mock(CurrentUserProvider.class);
  private final RoleAuthorizationInterceptor interceptor =
      new RoleAuthorizationInterceptor(currentUserProvider);

  @Test
  void allowsNonHandlerMethodWithoutAuth() {
    boolean allowed =
        interceptor.preHandle(
            new MockHttpServletRequest(), new MockHttpServletResponse(), new Object());
    assertTrue(allowed);
  }

  @Test
  void allowsUnannotatedHandlerMethodWithoutAuth() throws NoSuchMethodException {
    Method method = PublicController.class.getDeclaredMethod("health");
    HandlerMethod handler = new HandlerMethod(new PublicController(), method);

    boolean allowed =
        interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), handler);
    assertTrue(allowed);
  }

  @Test
  void throwsAuthenticationRequiredWhenUnauthenticated() throws NoSuchMethodException {
    MockHttpServletRequest request = new MockHttpServletRequest();
    Method method = ClassProtectedController.class.getDeclaredMethod("read");
    HandlerMethod handler = new HandlerMethod(new ClassProtectedController(), method);
    when(currentUserProvider.getCurrentUser(request)).thenReturn(Optional.empty());

    AuthenticationRequiredException ex =
        assertThrows(
            AuthenticationRequiredException.class,
            () -> interceptor.preHandle(request, new MockHttpServletResponse(), handler));
    assertEquals("AUTHENTICATION_REQUIRED", ex.getCode());
  }

  @Test
  void throwsAccessDeniedWhenRoleDoesNotMatch() throws NoSuchMethodException {
    MockHttpServletRequest request = new MockHttpServletRequest();
    Method method = MethodProtectedController.class.getDeclaredMethod("supportOnly");
    HandlerMethod handler = new HandlerMethod(new MethodProtectedController(), method);
    when(currentUserProvider.getCurrentUser(request))
        .thenReturn(Optional.of(new CurrentUser(10, AccountRole.CUSTOMER)));

    AccessDeniedException ex =
        assertThrows(
            AccessDeniedException.class,
            () -> interceptor.preHandle(request, new MockHttpServletResponse(), handler));
    assertEquals("ACCESS_DENIED", ex.getCode());
  }

  @Test
  void allowsAuthorizedRoleAndStoresRequestAttribute() throws NoSuchMethodException {
    MockHttpServletRequest request = new MockHttpServletRequest();
    Method method = ClassProtectedController.class.getDeclaredMethod("read");
    HandlerMethod handler = new HandlerMethod(new ClassProtectedController(), method);
    CurrentUser admin = new CurrentUser(7, AccountRole.ADMIN);
    when(currentUserProvider.getCurrentUser(request)).thenReturn(Optional.of(admin));

    boolean allowed = interceptor.preHandle(request, new MockHttpServletResponse(), handler);

    assertTrue(allowed);
    assertEquals(admin, request.getAttribute(CurrentUser.REQUEST_ATTRIBUTE));
  }

  @Test
  void customCurrentUserProviderBeanOverridesDefaultProvider() {
    new ApplicationContextRunner()
        .withUserConfiguration(CustomProviderConfig.class, SecurityWebConfig.class)
        .run(
            context -> {
              CurrentUserProvider resolved = context.getBean(CurrentUserProvider.class);
              assertSame(CustomProviderConfig.CUSTOM_PROVIDER, resolved);
              assertTrue(context.getBeansOfType(RoleAuthorizationInterceptor.class).size() == 1);
            });
  }

  @TestConfiguration
  static class CustomProviderConfig {
    static final CurrentUserProvider CUSTOM_PROVIDER =
        request -> Optional.of(new CurrentUser(99, AccountRole.ADMIN));

    @Bean
    CurrentUserProvider customCurrentUserProvider() {
      return CUSTOM_PROVIDER;
    }
  }

  static class PublicController {
    public void health() {}
  }

  @RequireRole({AccountRole.ADMIN})
  static class ClassProtectedController {
    public void read() {}
  }

  static class MethodProtectedController {
    @RequireRole(AccountRole.SUPPORT)
    public void supportOnly() {}
  }
}
