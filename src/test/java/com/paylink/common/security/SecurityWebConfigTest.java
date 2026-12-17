package com.paylink.common.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.common.exception.GlobalExceptionHandler;
import com.paylink.domain.account.AccountRole;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(SecurityWebConfigTest.TestProtectedController.class)
@Import({
  GlobalExceptionHandler.class,
  SecurityWebConfig.class,
  SecurityWebConfigTest.CustomProviderConfig.class,
  SecurityWebConfigTest.TestProtectedController.class
})
class SecurityWebConfigTest {

  @Autowired private MockMvc mockMvc;

  @Test
  void customCurrentUserProviderBeanOverridesDefaultHeaderProvider() throws Exception {
    // Even without X-Caller-Id header, the custom CurrentUserProvider resolves ADMIN.
    mockMvc
        .perform(get("/test/protected"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.userId").value(77))
        .andExpect(jsonPath("$.role").value("ADMIN"));
  }

  @TestConfiguration
  static class CustomProviderConfig {
    @Bean
    CurrentUserProvider customCurrentUserProvider() {
      return request -> Optional.of(new CurrentUser(77, AccountRole.ADMIN));
    }
  }

  @RestController
  @RequireRole(AccountRole.ADMIN)
  static class TestProtectedController {
    @GetMapping("/test/protected")
    CurrentUser me(jakarta.servlet.http.HttpServletRequest request) {
      return (CurrentUser) request.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    }
  }
}
