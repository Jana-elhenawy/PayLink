package com.paylink.common.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;

@ExtendWith(MockitoExtension.class)
class HeaderCurrentUserProviderTest {

  @Mock private CallerAccountRepository callerAccountRepository;

  @InjectMocks private HeaderCurrentUserProvider provider;

  @ParameterizedTest
  @EnumSource(AccountRole.class)
  void resolvesActualDatabaseRoleForExistingAccount(AccountRole dbRole) {
    UserAccount account = mockAccount(42, dbRole);
    when(callerAccountRepository.findById(42)).thenReturn(Optional.of(account));

    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader(HeaderCurrentUserProvider.CALLER_ID_HEADER, "42");

    Optional<CurrentUser> result = provider.getCurrentUser(request);

    assertTrue(result.isPresent());
    assertEquals(42, result.get().userId());
    assertEquals(dbRole, result.get().role());
    verify(callerAccountRepository).findById(42);
  }

  @Test
  void ignoresClientSuppliedRoleHeaderAndUsesDatabaseRole() {
    UserAccount customer = mockAccount(10, AccountRole.CUSTOMER);
    when(callerAccountRepository.findById(10)).thenReturn(Optional.of(customer));

    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader(HeaderCurrentUserProvider.CALLER_ID_HEADER, "10");
    request.addHeader("X-User-Role", "ADMIN");

    Optional<CurrentUser> result = provider.getCurrentUser(request);

    assertTrue(result.isPresent());
    assertEquals(10, result.get().userId());
    assertEquals(AccountRole.CUSTOMER, result.get().role());
  }

  @Test
  void returnsEmptyWhenOnlyClientRoleHeaderIsSentWithoutCallerId() {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("X-User-Role", "ADMIN");

    assertTrue(provider.getCurrentUser(request).isEmpty());
    verifyNoInteractions(callerAccountRepository);
  }

  @Test
  void returnsEmptyWhenCallerIdMissingBlankMalformedOrNonPositive() {
    assertTrue(provider.getCurrentUser(null).isEmpty());
    assertTrue(provider.getCurrentUser(new MockHttpServletRequest()).isEmpty());

    MockHttpServletRequest blank = new MockHttpServletRequest();
    blank.addHeader(HeaderCurrentUserProvider.CALLER_ID_HEADER, "  ");
    assertTrue(provider.getCurrentUser(blank).isEmpty());

    MockHttpServletRequest malformed = new MockHttpServletRequest();
    malformed.addHeader(HeaderCurrentUserProvider.CALLER_ID_HEADER, "abc");
    assertTrue(provider.getCurrentUser(malformed).isEmpty());

    MockHttpServletRequest zero = new MockHttpServletRequest();
    zero.addHeader(HeaderCurrentUserProvider.CALLER_ID_HEADER, "0");
    assertTrue(provider.getCurrentUser(zero).isEmpty());

    MockHttpServletRequest negative = new MockHttpServletRequest();
    negative.addHeader(HeaderCurrentUserProvider.CALLER_ID_HEADER, "-5");
    assertTrue(provider.getCurrentUser(negative).isEmpty());

    verifyNoInteractions(callerAccountRepository);
  }

  @Test
  void returnsEmptyWhenAccountDoesNotExistInDatabase() {
    when(callerAccountRepository.findById(999)).thenReturn(Optional.empty());

    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader(HeaderCurrentUserProvider.CALLER_ID_HEADER, "999");

    assertTrue(provider.getCurrentUser(request).isEmpty());
    verify(callerAccountRepository).findById(999);
  }

  @Test
  void currentUserRejectsNullOrNonPositiveUserId() {
    assertThrows(NullPointerException.class, () -> new CurrentUser(null, AccountRole.ADMIN));
    assertThrows(NullPointerException.class, () -> new CurrentUser(1, null));
    assertThrows(IllegalArgumentException.class, () -> new CurrentUser(0, AccountRole.ADMIN));
  }

  private static UserAccount mockAccount(Integer id, AccountRole role) {
    UserAccount account = mock(UserAccount.class);
    when(account.getId()).thenReturn(id);
    when(account.getAccountRole()).thenReturn(role);
    return account;
  }
}
