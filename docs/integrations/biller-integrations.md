# Biller Catalog and External Biller Integrations

Owner: **Youssef (Amgad)** — one person. The separate "Amgad" row in `docs/PROJECT.md` is a documentation defect and should be merged into this owner.

This module owns the biller catalog, the common adapter contract, the three external biller integrations, callback authentication/idempotency, and profile-gated local mock billers. It does **not** own payment lifecycle, wallet/ledger state, audit logging, or admin authorization.

---

## 1. Implemented features

### Biller catalog

- `BILLER` and `SERVICE` catalog entities, repositories, service, DTOs, and REST controllers.
- Add, edit, and disable billers and services through the admin API.
- Public, read-only catalog API for active billers/services.
- Validation for required input fields, service category, positive amount bounds, and two-decimal money values (`CreateBillerRequest`, `UpdateBillerRequest`, `CreateServiceRequest`, `UpdateServiceRequest`, and `BillerCatalogService`).
- Inactive biller/service returns `BILLER_DISABLED`.
- Unknown biller returns `BILLER_NOT_FOUND`; unknown service returns `UNSUPPORTED_SERVICE`.
- Catalog responses expose no credential values or routing secrets.

### Common integration contract

- `BillerAdapter` with `providerCode`, `apiVersion`, `inquire`, `submitPayment`, `queryStatus`, `handleCallback`, and `supports`.
- `BillerAdapterFactory` performs API-version-aware selection by catalog `providerCode` and `BillerAdapter.supports(BillerRouting)`, rejecting blank provider codes, duplicate `(providerCode, apiVersion)` beans, and ambiguous multi-adapter matches.
- `BillerIntegrationService` implements Mazen's `BillerPort` without importing provider-specific classes. Integration, factory, HTTP client, adapter, and callback components are gated behind `@Profile("billers")` so the default profile retains `PaymentPortConfiguration.fallbackBillerPort()` while catalog endpoints/services remain available.
- `BillerRouting` carries only non-secret routing data; credentials are represented by environment-variable references.
- Normalized outcomes use `BillerPort.BillerOutcome`: `CONFIRMED`, `ACCEPTED`, `REFUSED`, `UNKNOWN`.
- Every provider call uses the configured timeout (default 10 seconds), with reusable per-route `RestClient` instances in `ProviderHttpClient`.
- Transport errors, timeouts, HTTP 5xx responses, malformed responses, and unmapped statuses become `UNKNOWN`, never definitive `REFUSED`.
- Pre-flight catalog/validation errors (`BILLER_DISABLED`, `BILLER_NOT_FOUND`, `UNSUPPORTED_SERVICE`, and invalid biller/service input) are handled before provider calls: `BillerIntegrationService.submitPayment` returns definitive non-provider `REFUSED` outcomes (never `UNKNOWN`), and `BillerIntegrationService.inquire` preserves the catalog/validation error code.
- Provider/transport/config-runtime failures (timeouts, lost responses, HTTP 5xx/connection failures, malformed/unmapped provider responses, missing adapter/provider config at call time) remain `UNKNOWN` (or accurate adapter configuration error codes) and never become definitive `REFUSED`.
- `InquiryAmountCache` records inquired amounts for 10 minutes with `Locale.ROOT`-normalized keys to enforce AquaCo's "no payment above inquired amount" rule; entries are invalidated on definitive AquaCo `CONFIRMED`/`REFUSED` payment outcomes and retained on `UNKNOWN`.
- `BillerIntegrationService.checkPaymentStatus(BillerStatusQuery)` overrides the payment port default and bridges it to the internal `queryStatus(BillerStatusCommand)` hook: all five query fields and all five result fields (outcome, biller transaction reference, error code, error message, `observedAt`) are mapped unchanged. A null query or a null provider result returns payment-side `BillerStatusResult.unknown(...)`; an integration exception yields a payment-side `UNKNOWN` result while preserving the internal hook's error code (`BILLER_UNAVAILABLE`). No payment-state, wallet/ledger, refund, or reconciliation side effects are added.

### Provider integrations

- **ElectroCo:** REST/JSON v2, HMAC-SHA256 signed requests, exact EGP-to-piasters conversion using `BigDecimal` (`RoundingMode.UNNECESSARY`), structured HTTP 4xx refusal/not-found parsing vs HTTP 5xx `UNKNOWN`, optional `requestedAmount` for meter inquiries, and explicit `INVALID_INPUT` / config error handling.
- **AquaCo:** SOAP/XML over HTTP, namespace-aware parsing, SOAP fault handling, XXE/DTD disabled, refused-code mapping, and inquiry-cache enforcement.
- **TopUpNet:** REST/JSON submit, `ACCEPTED` kept pending, status re-query, authenticated callback endpoint, duplicate-safe and concurrency-safe callback recording, normalized Spring event publication.

### Mock billers

- In-process configurable mocks for all three providers.
- Active only with the `mock-billers` Spring profile.
- Repeatable scenarios via `X-Mock-Scenario` header and global configuration.

---

## 2. REST endpoints

### Public catalog

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/billers` | List active billers and their active services |
| `GET` | `/api/v1/billers/{billerCode}` | Get one active biller |
| `GET` | `/api/v1/billers/{billerCode}/services/{serviceCode}` | Get one active service |

### Admin catalog

**Authorization is not enforced yet.** Shrouk's admin/security module must protect these paths.

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/v1/admin/billers` | Register a biller |
| `PUT` | `/api/v1/admin/billers/{billerCode}` | Edit or disable a biller |
| `POST` | `/api/v1/admin/billers/{billerCode}/services` | Register a service |
| `PUT` | `/api/v1/admin/billers/{billerCode}/services/{serviceCode}` | Edit or disable a service |

### Provider callback

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/v1/billers/callbacks/topupnet` | Authenticated TopUpNet callback |

The callback consumes `application/json`, verifies the raw body signature, and responds with `PROCESSED`, `DUPLICATE`, `IGNORED`, or `REJECTED`. Authentication and validation failures use the standard PayLink error payload with `401` or `400`.

**Callback ownership and dependency constraint (current):**
- Callback HTTP handling, signature verification, duplicate/idempotency recording, and normalized event publication are biller-module responsibilities (`com.paylink.biller.callback.*`, gated behind `@Profile("billers")`).
- `TopUpNetCallbackService` persists idempotency records via `CallbackEventWriter` (`REQUIRES_NEW`) and publishes `BillerCallbackEvent` (`com.paylink.biller.contract`) only after a new definitive (`CONFIRMED` or `REFUSED`) callback is accepted and persisted; `ACCEPTED`, unmapped (`UNKNOWN`), duplicate, and conflicting callbacks are never published.
- `CallbackStateLookup` is a biller-owned seam (`com.paylink.biller.callback.service`) for optional payment-state lookup by reference. It does not import payment services or entities.
- Because the biller module imports `com.paylink.payment.port.BillerPort` and `BillerCallbackEvent` / `CallbackStateLookup` currently live inside `com.paylink.biller.*`, direct `payment -> biller` imports would create a circular package dependency (`payment <-> biller`). This branch introduces **no** `payment -> biller` dependency and does **not** move or edit `BillerPort` or other payment-owned contracts; relocating callback event/lookup contracts to a shared or payment-owned port package requires an explicit cross-team integration step.

### Local mock endpoints (`mock-billers` profile only)

| Method | Path |
|---|---|
| `POST` | `/mock/electroco/inquiry` |
| `POST` | `/mock/electroco/payment` |
| `POST` | `/mock/aquaco/soap` |
| `POST` | `/mock/topupnet/payment` |
| `GET` | `/mock/topupnet/status` |
| `GET` | `/mock/topupnet/next-callback` |

---

## 3. Adapter contract

```java
public interface BillerAdapter {
  String providerCode();
  default String apiVersion() { return null; }
  BillerInquiryResult inquire(BillerInquiryCommand command, BillerRouting routing);
  BillerPaymentResult submitPayment(BillerPaymentCommand command, BillerRouting routing);
  default BillerStatusResult queryStatus(BillerStatusCommand command, BillerRouting routing) { ... }
  default CallbackHandlingResult handleCallback(BillerCallback callback, BillerRouting routing) { ... }
  default boolean supports(BillerRouting routing) { ... }
}
```

Rules:

1. Payment Processing imports only `BillerPort`; it never imports `ElectroCoAdapter`, `AquaCoAdapter`, `TopUpNetAdapter`, or provider DTOs.
2. A new biller (or API version) is added by registering a `BillerAdapter` bean with distinct `(providerCode, apiVersion)` and one catalog/provider configuration entry.
3. Adapters return the shared `BillerPort.BillerOutcome` enum.
4. Provider-specific field names, SOAP elements, code lists, paths, and headers are configuration-driven because the repository does not contain the official contracts.
5. No adapter stores or returns secret values.

### Outcome semantics

| Outcome | Meaning | Required payment/wallet behavior (owned by Payment/Wallet) |
|---|---|---|
| `CONFIRMED` | Biller operation completed | Capture held funds only for `CONFIRMED` |
| `ACCEPTED` | Request accepted; final confirmation pending | Keep funds held (`SENT_TO_BILLER`) |
| `REFUSED` | Definitive failure | Release held funds only for definitive `REFUSED` |
| `UNKNOWN` | Result cannot currently be established (timeout, 5xx, transport, malformed/unmapped) | Keep funds held; **never automatically release or refund `UNKNOWN`** |

This branch implements biller normalization only. It does **not** implement wallet hold release, payment-state transitions, fee/commission calculation, reconciliation, or database migration execution.

**Status re-query integration boundary:**
- `origin/feature/payment-core` (`955fd2a`) declares `BillerStatusQuery`, `BillerStatusResult`, and the default `BillerPort.checkPaymentStatus(BillerStatusQuery)` method; `PaymentService.inquireBill` there also preserves `BillerInquiryResult.errorCode()`. Those payment-owned files are consumed as provided and are not modified here.
- `BillerIntegrationService.queryStatus(BillerStatusCommand)` remains the internal biller-owned hook. It uses `BillerCatalogService.routingForStatusQuery`, so in-flight `UNKNOWN` payments remain re-queriable even after a biller/service is disabled per `DR-16`; its existing catalog/transport error handling is preserved.
- `BillerIntegrationService.checkPaymentStatus(BillerStatusQuery)` maps `paymentReference`, `billerCode`, `serviceCode`, `accountIdentifier`, and `billerTransactionReference` into `BillerStatusCommand`, delegates to `queryStatus(...)`, then maps `outcome`, `billerTransactionReference`, `errorCode`, `errorMessage`, and `observedAt` back to the payment-side record. Null query and null provider result yield payment-side `UNKNOWN`; exceptions are handled by `queryStatus(...)` as `UNKNOWN`. Only the biller-owned service/test files changed for this bridge; no shared contract, migration, or payment file was copied or edited.

---

## 4. Provider mappings

### ElectroCo

- Only `v2` is implemented; `v1` is rejected (`supports(routing)` returns `false`, and direct adapter calls return `ELECTROCO_API_VERSION_UNSUPPORTED`) because no v1 specification exists in the repository.
- Request JSON is serialized canonically from configured logical fields (`reference`, `account`, `amount`).
- Signature: HMAC-SHA256 hex of the exact serialized request bytes, sent in the configured signature header (default local mock value `X-Signature`).
- Amount conversion: EGP `BigDecimal.setScale(2, RoundingMode.UNNECESSARY)`, then `movePointRight(2).longValueExact()` to piasters. Response piasters are converted back with `movePointLeft(2).setScale(2, RoundingMode.UNNECESSARY)`.
- Confirmed/refused/not-found values are configurable lists.
- Structured HTTP 4xx definitive refusals/not-found responses map to `REFUSED` / `BILL_NOT_FOUND`; HTTP 5xx, transport errors, malformed JSON, and timeouts remain `UNKNOWN`.
- Definitive provider refusal -> `REFUSED`.

### AquaCo

- SOAP 1.1 envelope over HTTP, `text/xml`.
- Operation names, namespace, request elements, response elements, and code lists are configurable.
- XML parser disallows DOCTYPE and external entities.
- Inquiry SOAP fault or missing amount -> `billFound=false` with a non-definitive error code.
- Payment SOAP fault -> `UNKNOWN`.
- Payment above the cached inquired amount -> `REFUSED` with `AMOUNT_ABOVE_BILL`, without calling the provider.
- `Status` re-query supports confirmed/refused/unknown normalization.

### TopUpNet

- Submit REST/JSON with configured payment-reference, status, and event-id field names.
- `ACCEPTED`/`PENDING` -> `ACCEPTED`; `SUCCESS`/`CONFIRMED` -> `CONFIRMED`; `FAILED`/`FAILED_BY_BILLER` -> `REFUSED`; anything else -> `UNKNOWN`.
- Callback authentication: HMAC-SHA256 over the **raw** request bytes, constant-time comparison with the configured secret.
- Event key: `E:<eventId>` when present, otherwise `H:<SHA-256 of raw payload>`.
- A unique constraint plus `REQUIRES_NEW` persistence makes concurrent duplicates safe.
- Callbacks that conflict with a final payment state, reference an unknown payment, or carry an unmapped/accepted status are recorded as `IGNORED` and are **not** published.
- Accepted callbacks are persisted with `outcome = ACCEPTED` and publish no lifecycle transition; the later success/failure callback does.
- Missing callbacks are not treated as proof of failure. This module does not trigger refunds.
- `BillerCallbackEvent` is published for payment/recovery consumers (see the callback ownership/dependency constraint in Section 2).

---

## 5. Local mock instructions

Run with both profiles:

```bash
SPRING_PROFILES_ACTIVE=billers,mock-billers
```

Point the three provider base URLs at the same local application:

```bash
ELECTROCO_BASE_URL=http://localhost:8080
AQUACO_BASE_URL=http://localhost:8080
TOPUPNET_BASE_URL=http://localhost:8080
ELECTROCO_SIGNING_SECRET=mock-signing-secret
TOPUPNET_CALLBACK_SECRET=mock-callback-secret
```

Scenarios are selected with `X-Mock-Scenario`:

| Scenario | Behavior |
|---|---|
| `SUCCESS` | Definitive success / normal bill |
| `REFUSED` | Definitive refusal |
| `FAILED` | TopUpNet failure |
| `ACCEPTED` | TopUpNet pending acceptance (default for submit) |
| `UNKNOWN` / `FUTURE_STATUS` | Unmapped response |
| `ERROR` | Provider error response |
| `MALFORMED` | Malformed AquaCo XML |
| `SOAP_FAULT` | AquaCo SOAP fault |
| `TIMEOUT` | Forces 15 s delay to exercise the client timeout |

Global delay can also be set with `paylink.billers.mock.delay-millis`.

To simulate an authenticated TopUpNet callback:

1. Call `GET /mock/topupnet/next-callback?reference=PAY-1&status=SUCCESS&eventId=EVENT-1`.
2. Read `payload`, `signature`, and `path` from the response.
3. POST `payload` to `path` with header `X-TopUpNet-Signature: <signature>` and content type `application/json`.

The mock controller is annotated `@Profile("mock-billers")`. Do not enable that profile in any deployed environment.

---

## 6. Configuration and environment variables

Config lives in `src/main/resources/application-billers.yml`, loaded when the `billers` profile is active. No secret value is committed; secret fields default to an empty string and are populated from environment variables.

| Variable | Purpose |
|---|---|
| `ELECTROCO_BASE_URL` | ElectroCo provider base URL |
| `AQUACO_BASE_URL` | AquaCo provider base URL |
| `TOPUPNET_BASE_URL` | TopUpNet provider base URL |
| `ELECTROCO_SIGNING_SECRET` | ElectroCo request-signing secret |
| `TOPUPNET_CALLBACK_SECRET` | TopUpNet callback verification secret |

Key properties:

- `paylink.billers.default-timeout` (default `10s`)
- `paylink.billers.providers.<CODE>.{base-url,api-version,timeout,credential-reference}`
- `paylink.billers.electroco.{inquiry-path,payment-path,signature-header,signing-secret,amount-unit,request-fields,response-fields,confirmed-values,refused-values,not-found-values}`
- `paylink.billers.aquaco.{soap-path,namespace,inquiry-operation,payment-operation,status-operation,request-elements,response-elements,success-codes,refused-codes,not-found-codes}`
- `paylink.billers.topupnet.{payment-path,status-path,signature-header,callback-secret,callback-secret-reference,payment-reference-field,status-field,event-id-field,accepted-values,success-values,failed-values}`
- `paylink.billers.mock.{scenario,delay-millis}`

The configured paths/field names are the **local mock contract**, not a claim about a real provider specification.

---

## 7. Tests and results

Baseline (before the status bridge), on this branch against the pre-contract payment base:

```powershell
& 'C:\Program Files\JetBrains\IntelliJ IDEA 2026.3.1\plugins\maven-plugin\lib\maven3\bin\mvn.cmd' `
  -f 'C:\Users\Youssef\IdeaProjects\PayLink\pom.xml' test
```

- **252 tests run, 0 failures, 0 errors, 0 skipped.** (141 payment/application tests from `origin/feature/payment-core` `1b2c440` and 111 biller-module tests.)

Combined verification (status bridge):

The bridge was verified in a temporary directory outside the repository, created from `origin/feature/payment-core` (`955fd2a`) with only biller-owned source, test, and documentation files overlaid. No branch merge, rebase, cherry-pick, checkout, reset, stash, commit, or push was performed.

```powershell
& 'C:\Program Files\JetBrains\IntelliJ IDEA 2026.3.1\plugins\maven-plugin\lib\maven3\bin\mvn.cmd' `
  -f '<temp-dir>\pom.xml' -B test '-Dtest=!PayLinkApplicationTests'
```

- **364 tests run, 0 failures, 0 errors, 0 skipped — BUILD SUCCESS.** `BillerIntegrationServiceTest` ran 20 tests (13 existing + 7 new bridge tests), all passing.
- Unfiltered `mvn -B test` on the same combined tree runs **365 tests with 0 failures and 1 error**: `PayLinkApplicationTests` requires a Docker/Testcontainers SQL Server environment that is not available locally. That payment-core/Jana-owned class was not modified here and is unrelated to the bridge.

Coverage areas:

- Catalog validation, activation, exact decimal limits, routing (`routingFor` and `routingForStatusQuery`), and error codes.
- Adapter factory selection (case-insensitive and version-aware), missing/unsupported adapters, blank provider codes, duplicate `(providerCode, apiVersion)` beans, and ambiguous multi-adapter matches.
- `BillerPort` bridge and profile gating: `fallbackBillerPort` in default profile vs `billerIntegrationService` and callback beans in `billers` profile, confirmed passthrough, transport failure -> `UNKNOWN`, pre-flight catalog refusals (`BILLER_DISABLED`, `BILLER_NOT_FOUND`, `UNSUPPORTED_SERVICE`), missing adapter -> `UNKNOWN`, null-command safety, and status-query on disabled billers.
- Status bridge: `CONFIRMED` / `ACCEPTED` / `REFUSED` / `UNKNOWN` passthrough with all five result fields preserved, all five query fields verified in the delegated `BillerStatusCommand`, null query, null provider result, and provider exception handling.
- ElectroCo: signed request, optional `requestedAmount`, non-positive `requestedAmount` rejection (`INVALID_INPUT`), exact piasters conversion, confirmed/refused/not-found, HTTP 4xx structured refusal vs HTTP 5xx `UNKNOWN`, malformed JSON, timeout, missing secret/field config, unsupported amount unit, invalid local input, and v1 rejection.
- AquaCo: inquiry/payment/status mapping, `InquiryAmountCache` case-insensitive hits and `CONFIRMED`/`REFUSED` invalidation vs `UNKNOWN` retention, overpayment refusal, invalid local inputs, missing routing/element config (`AQUACO_ROUTING_MISSING` / `AQUACO_FIELD_CONFIG_MISSING`), SOAP fault, malformed XML, DTD/XXE rejection, timeout, and mock controller inquiry compatibility.
- TopUpNet: accepted/confirmed/refused/unmapped, missing/invalid amount/account/reference rejection (`INVALID_INPUT`), missing field config (`TOPUPNET_FIELD_CONFIG_MISSING`), status query, timeout.
- Callbacks: valid signature, invalid signature, missing secret, repeated event, `eventId`-omitted hash fallback, concurrent duplicate, final-state conflict, unknown reference, `ACCEPTED` (`outcome = ACCEPTED`) and unmapped (`UNKNOWN`) statuses, `FAILED` -> `REFUSED` publication, and malformed payload.
- Controller behavior for catalog (`GET`, `POST`, `PUT`, Bean Validation, error mapping) and callback endpoints.
- Mock endpoints, profile gate, configurable scenarios, and signed callback generation.

**Formatting & coverage limitations:**
- No JaCoCo/Cobertura plugin is configured in `pom.xml`, so no coverage percentage is claimed.
- `pom.xml` targets Java 21; under a local JDK 25 runtime, `spotless:check` (`google-java-format` inside `spotless-maven-plugin:2.43.0`) fails with `NoSuchMethodError` on `DeferredDiagnosticHandler.getDiagnostics()`, so Spotless check must be run under JDK 21 in CI.

---

## 8. Unresolved specifications and limitations

1. The official PayLink Student Brief PDF/DOCX is not in the repository. `docs/requirements.md` was used as the available baseline.
2. No existing ElectroCo v1 implementation exists. Exact v1/v2 endpoint paths and renamed JSON field names are unknown.
3. ElectroCo v2 status/re-query endpoint is unspecified; `queryStatus` returns `UNKNOWN`.
4. Exact AquaCo SOAP namespace, operation names, element names, and complete refusal-code list are absent.
5. Exact TopUpNet callback JSON field names, header name, algorithm, and event-ID contract are absent. AMB-26 requires authentication but leaves the mechanism as a design choice; HMAC-SHA256 over raw bytes was chosen and is configurable.
6. Database alignment & migration gaps: `V8__create_biller_catalog_and_callbacks.sql` (renumbered from `V2__` to avoid colliding with `V2__create_wallets.sql`) was added earlier, `pom.xml` has no Flyway/Liquibase dependency or embedded test DB (so `@DataJpaTest` repository tests are not present here), and the migration / biller JPA entities do not yet fully match Jana's schema conventions:
   - **Primary keys / FK IDs:** the migration and `BillerEntity` (`billerId`), `BillerServiceEntity` (`serviceId`), and `CallbackEventEntity` (`eventId`) use `UNIQUEIDENTIFIER` / `UUID` instead of Jana's `INT IDENTITY(1,1)` / `Integer` standard.
   - **Money precision:** the migration and `BillerServiceEntity` (`minAmount`, `maxAmount`) use `DECIMAL(19,2)` / `precision = 19, scale = 2` instead of `DECIMAL(18,2)`.
   - **Table names & column definitions:** the migration and the biller entities use uppercase `dbo.BILLER`, `dbo.SERVICE`, `dbo.CALLBACK_EVENT` without explicit `columnDefinition`, whereas payment-core aligns the entities to lowercase `dbo.biller`, `dbo.service`, `dbo.callback_event` and explicit `varchar(...)` / `nvarchar(...)` / `datetime2(0)` definitions.
   - **Migration version numbering:** `V2__create_biller_catalog_and_callbacks.sql` collides with Jana's `V2__create_wallets.sql`, so the integrated branch uses `V8__create_biller_catalog_and_callbacks.sql` instead.
   The migration and entity schema types must not be modified here and must be aligned with Jana/Mazen during cross-branch integration.
7. Admin authorization and audit records required by AC-06.6/AC-06.7 are not implemented because no security/audit module exists on this branch.
8. `BillerCallbackEvent` is published, and `CallbackStateLookup` is defined, but no payment-side consumer/implementation exists on this branch (see Section 2 for the circular-dependency constraint).
9. `origin/feature/payment-core` (`955fd2a`) includes synchronous `REFUSED` hold release in `PaymentService.applyBillerResult`, declares `BillerStatusQuery` / `BillerStatusResult` / `BillerPort.checkPaymentStatus`, and preserves `BillerInquiryResult.errorCode()` in `PaymentService.inquireBill`. This branch implements the corresponding biller-side bridge; payment-side recovery/refund/reconciliation consumers of the status hook remain Mazen's work and are not implemented here.
10. `InquiryAmountCache` is in-process with a 10-minute TTL. A clustered deployment should replace it with a shared store.
11. NetCo CSV integration and settlement-file generation were not implemented; NetCo is optional and did not block required work.
12. Docker Compose and `application.yml` were not changed.

---

## 9. Coordination tasks

### Mazen (payment lifecycle)

- The shared status contract is available on `feature/payment-core` (`955fd2a`), and `PaymentService.inquireBill` now preserves `BillerInquiryResult.errorCode()`; no further action is needed for the biller-side bridge. Payment-side recovery/refund/reconciliation consumers of `BillerPort.checkPaymentStatus` remain Mazen-owned.
- Align cross-module callback event / state-lookup ownership (moving `BillerCallbackEvent` / `CallbackStateLookup` or using a shared/payment-owned port) and wire the payment-side listener so async callbacks trigger lifecycle/refund transitions without creating a `payment <-> biller` dependency cycle.
- Keep `PaymentService` holding funds for `ACCEPTED` and `UNKNOWN` (never auto-refunding `UNKNOWN`), capturing only `CONFIRMED`, and releasing holds only on definitive `REFUSED`. (Synchronous `REFUSED` release is already merged from `1b2c440`; async callback/recovery handling depends on the consumer/recovery integration.)

### Jana (database foundation)

- Review and align `V8__create_biller_catalog_and_callbacks.sql` (renumbered from `V2__` to avoid colliding with `V2__create_wallets.sql`; `INT IDENTITY(1,1)` vs `UNIQUEIDENTIFIER`/`UUID`, `DECIMAL(18,2)` vs `DECIMAL(19,2)`, lowercase table names, and JPA `columnDefinition`s) with the master schema before executing Flyway migrations.
- Add Flyway/Liquibase dependency/runtime and verify migrations execute cleanly on SQL Server.
- Coordinate catalog seed data (`ELECTROCO`, `AQUACO`, `TOPUPNET`) and table naming (`SERVICE`, `BILLER`, `CALLBACK_EVENT`), and confirm the `SERVICE` table name does not conflict with the physical ERD naming in the final merged design.

### Shrouk (admin, audit, notifications)

- Protect `/api/v1/admin/billers/**` with admin authorization (AC-06.6).
- Add audit events for biller/service create, edit, and disable (AC-06.7).
- Optionally consume callback events for support/notification visibility.

### Team

- Correct `docs/PROJECT.md` so **Youssef (Amgad)** is one owner, not two people.
- Supply the real provider contracts so configuration defaults can be replaced with exact values.
- Review this module before merging into the shared branch.

---

## 10. Files and packages owned by this module

Main:

- `com.paylink.biller.catalog.*`
- `com.paylink.biller.contract.*`
- `com.paylink.biller.factory.*`
- `com.paylink.biller.integration.*`
- `com.paylink.biller.callback.*`
- `com.paylink.biller.mock.*`
- `com.paylink.biller.config.*`
- `com.paylink.biller.exception.*`
- `src/main/resources/application-billers.yml`
- `src/main/resources/db/migration/V8__create_biller_catalog_and_callbacks.sql` (renumbered from `V2__` to avoid colliding with `V2__create_wallets.sql`)

Tests mirror the same packages under `src/test/java/com/paylink/biller/`.

No files in `com.paylink.payment.*`, Jana's `V1` migration, `application.yml`, or `docker-compose.yml` were modified.
