# ADR-003: Temporary Server-Resolved Role Guard

- **Status:** Accepted
- **Stories:** US-20, US-21, US-24, US-25, NFR-09 (Section 9.3)

## Context

PayLink's authentication/login module is not yet implemented, and the project explicitly avoids Spring Security in this phase. However, all staff endpoints (`/api/audit`, `/api/support/**`, `/api/admin/**`) must enforce role-based access control (Section 9.3), log unauthorized access denials (NFR-09.8), and never trust client-supplied role headers (NFR-09.7).

## Decision

1. **Server-side role resolution (`CurrentUserProvider`):**
   - `CurrentUserProvider` (`com.paylink.common.security.CurrentUserProvider`) defines a swappable port returning `Optional<CurrentUser>`.
   - `HeaderCurrentUserProvider` reads only `X-Caller-Id` (never `X-User-Role` or any client-supplied role), queries `dbo.user_accounts` via read-only `CallerAccountRepository`, and resolves `AccountRole` (`com.paylink.domain.account.AccountRole`) from `UserAccount.getAccountRole()`.
   - Missing, malformed, non-positive, or unknown caller IDs return `Optional.empty()`.
2. **Declarative authorization (`@RequireRole` + `RoleAuthorizationInterceptor`):**
   - `RoleAuthorizationInterceptor` (`com.paylink.common.security.RoleAuthorizationInterceptor`) inspects `@RequireRole` on controller methods/classes.
   - Unauthenticated requests throw `AuthenticationRequiredException` (`401 AUTHENTICATION_REQUIRED`).
   - Unauthorized roles log a structured warning (caller `userId`, `role`, HTTP method, path, `ACCESS_DENIED`) and throw `AccessDeniedException` (`403 ACCESS_DENIED`).
   - `SecurityWebConfig` uses `ObjectProvider<CurrentUserProvider>` so a future token/session `CurrentUserProvider` bean replaces `HeaderCurrentUserProvider` without changing controllers or services.

## Consequences

- Client-side role spoofing is prevented even with the temporary header mechanism.
- Swapping to JWT/session authentication requires only providing a new `CurrentUserProvider` bean.
- **Pending dependency:** `AccountRole` currently includes `CUSTOMER`, `AGENT`, `SUPPORT`, and `ADMIN`. Adding `FINANCE` requires team approval to update `AccountRole` and the `CK_user_accounts_account_role` database constraint.
