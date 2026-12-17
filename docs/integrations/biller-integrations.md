# Biller Catalog and External Biller Integrations

Owner: **Youssef (Amgad)** — one person. The separate “Amgad” row in `docs/PROJECT.md` is a documentation defect and should be merged into this owner.

This module owns the biller catalog, the common adapter contract, the three external biller integrations, callback authentication/idempotency, and profile-gated local mock billers. It does **not** own payment lifecycle, wallet/ledger state, audit logging, or admin authorization.

---

## 1. Implemented features

### Biller catalog

- `BILLER` and `SERVICE` catalog entities, repositories, service, DTOs, and REST controllers.
- Add, edit, and disable billers and services through the admin API.
- Public, read-only catalog API for active billers/services.
- Validation for required input fields, service category, amount bounds, and two-decimal money values.
- Inactive biller/service returns `BILLER_DISABLED`.
- Unknown biller returns `BILLER_NOT_FOUND`; unknown service returns `UNSUPPORTED_SERVICE`.
- Catalog responses expose no credential values or routing secrets.

### Common integration contract

- `BillerAdapter` with `inquire`, `submitPayment`, `queryStatus`, `handleCallback`, and `supports`.
- `BillerAdapterFactory` selects exactly one adapter by catalog `providerCode`.
- `BillerIntegrationService` implements Mazen's `BillerPort` without importing provider-specific classes.
- `BillerRouting` carries only non-secret routing data; credentials are represented by environment-variable references.
- Normalized outcomes use `BillerPort.BillerOutcome`: `CONFIRMED`, `ACCEPTED`, `REFUSED`, `UNKNOWN`.
- Every provider call uses the configured timeout (default 10 seconds).
- Transport errors, timeouts, malformed responses, and unmapped statuses become `UNKNOWN`, never definitive `REFUSED`.
- `BILLER_DISABLED` is the only pre-flight condition mapped to definitive refusal.
- `InquiryAmountCache` records inquired amounts for 10 minutes to enforce AquaCo's “no payment above inquired amount” rule.

### Provider integrations

- **ElectroCo:** REST/JSON v2, HMAC-SHA256 signed requests, exact EGP↔piasters conversion using `BigDecimal`.
- **AquaCo:** SOAP/XML over HTTP, namespace-aware parsing, SOAP fault handling, XXE/DTD disabled, refused-code mapping.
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
  BillerInquiryResult inquire(BillerInquiryCommand command, BillerRouting routing);
  BillerPaymentResult submitPayment(BillerPaymentCommand command, BillerRouting routing);
  default BillerStatusResult queryStatus(BillerStatusCommand command, BillerRouting routing) { ... }
  default CallbackHandlingResult handleCallback(BillerCallback callback, BillerRouting routing) { ... }
  default boolean supports(BillerRouting routing) { ... }
}
```

Rules:

1. Payment Processing imports only `BillerPort`; it never imports `ElectroCoAdapter`, `AquaCoAdapter`, `TopUpNetAdapter`, or provider DTOs.
2. A new biller is added by registering one `BillerAdapter` bean and one catalog/provider configuration entry.
3. Adapters return the shared `BillerPort.BillerOutcome` enum.
4. Provider-specific field names, SOAP elements, code lists, paths, and headers are configuration-driven because the repository does not contain the official contracts.
5. No adapter stores or returns secret values.

### Outcome semantics

| Outcome | Meaning | Payment behavior |
|---|---|---|
| `CONFIRMED` | Provider definitively completed the payment | Complete; release/capture per Mazen's flow |
| `ACCEPTED` | Provider accepted asynchronously; still pending | Keep `SENT_TO_BILLER` |
| `REFUSED` | Provider definitively refused | Fail/release |
| `UNKNOWN` | Timeout, transport error, malformed/unmapped response | Unknown/held; **never refund solely because of this** |

Mazen owns the unknown retry orchestration (1, 5, and 15 minutes). `BillerIntegrationService.queryStatus(...)` is the seam for that orchestration.

---

## 4. Provider mappings

### ElectroCo

- Only `v2` is implemented; `v1` is rejected because no v1 specification exists in the repository.
- Request JSON is serialized canonically from configured logical fields (`reference`, `account`, `amount`).
- Signature: HMAC-SHA256 hex of the exact serialized request bytes, sent in the configured signature header (default local mock value `X-Signature`).
- Amount conversion: EGP `BigDecimal.setScale(2)`, then `movePointRight(2).longValueExact()` to piasters. Response piasters are converted back with `movePointLeft(2).setScale(2)`.
- Confirmed/refused/not-found values are configurable lists.
- Inconclusive response or timeout → `UNKNOWN`.
- Definitive provider refusal → `REFUSED`.

### AquaCo

- SOAP 1.1 envelope over HTTP, `text/xml`.
- Operation names, namespace, request elements, response elements, and code lists are configurable.
- XML parser disallows DOCTYPE and external entities.
- Inquiry SOAP fault or missing amount → `billFound=false` with a non-definitive error code.
- Payment SOAP fault → `UNKNOWN`.
- Payment above the cached inquired amount → `REFUSED` with `AMOUNT_ABOVE_BILL`, without calling the provider.
- `Status` re-query supports confirmed/refused/unknown normalization.

### TopUpNet

- Submit REST/JSON with configured payment-reference, status, and event-id field names.
- `ACCEPTED`/`PENDING` → `ACCEPTED`; `SUCCESS`/`CONFIRMED` → `CONFIRMED`; `FAILED`/`FAILED_BY_BILLER` → `REFUSED`; anything else → `UNKNOWN`.
- Callback authentication: HMAC-SHA256 over the **raw** request bytes, constant-time comparison with the configured secret.
- Event key: `E:<eventId>` when present, otherwise `H:<SHA-256 of raw payload>`.
- A unique constraint plus `REQUIRES_NEW` persistence makes concurrent duplicates safe.
- Callbacks that conflict with a final payment state, reference an unknown payment, or carry an unmapped/accepted status are recorded as `IGNORED` and are **not** published.
- Accepted callbacks publish no lifecycle transition; the later success/failure callback does.
- Missing callbacks are not treated as proof of failure. This module does not trigger refunds.
- `BillerCallbackEvent` is published for Mazen's payment module to consume.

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

Command used:

```powershell
& 'C:\Program Files\JetBrains\IntelliJ IDEA 2026.3.1\plugins\maven-plugin\lib\maven3\bin\mvn.cmd' `
  -f 'C:\Users\Youssef\IdeaProjects\PayLink\pom.xml' test
```

Result:

- **153 tests run, 0 failures, 0 errors, 0 skipped.**
- 89 tests existed before this module; 64 are new biller-module tests.

Coverage areas:

- Catalog validation, activation, exact decimal limits, routing, and error codes.
- Adapter factory selection, missing adapters, and duplicate beans.
- `BillerPort` bridge: confirmed passthrough, transport failure → `UNKNOWN`, disabled → `REFUSED`, missing adapter → `UNKNOWN`, status-query failure → `UNKNOWN`.
- ElectroCo: signed request, exact piasters conversion, confirmed/refused/unmapped, not-found, timeout, missing secret, v1 rejection.
- AquaCo: inquiry/payment/status mapping, overpayment refusal, SOAP fault, malformed XML, DTD/XXE rejection, timeout.
- TopUpNet: accepted/confirmed/refused/unmapped, status query, timeout.
- Callbacks: valid signature, invalid signature, missing secret, repeated event, concurrent duplicate, final-state conflict, unknown reference, accepted/unmapped statuses, malformed payload.
- Controller behavior for catalog and callback endpoints.
- Mock endpoints, profile gate, configurable scenarios, and signed callback generation.

**Coverage percentage:** no JaCoCo/Cobertura plugin is configured in `pom.xml`, so no trustworthy coverage percentage is available. No percentage is claimed.

---

## 8. Unresolved specifications and limitations

1. The official PayLink Student Brief PDF/DOCX is not in the repository. `docs/requirements.md` was used as the available baseline.
2. No existing ElectroCo v1 implementation exists. Exact v1/v2 endpoint paths and renamed JSON field names are unknown.
3. ElectroCo v2 status/re-query endpoint is unspecified; `queryStatus` returns `UNKNOWN`.
4. Exact AquaCo SOAP namespace, operation names, element names, and complete refusal-code list are absent.
5. Exact TopUpNet callback JSON field names, header name, algorithm, and event-ID contract are absent. AMB-26 requires authentication but leaves the mechanism as a design choice; HMAC-SHA256 over raw bytes was chosen and is configurable.
6. `V8__create_biller_catalog_and_callbacks.sql` was added, but the project has no Flyway/Liquibase dependency. Migration execution still depends on Jana's database foundation.
7. Admin authorization and audit records required by AC-06.6/AC-06.7 are not implemented because no security/audit module exists.
8. `BillerCallbackEvent` is published, but no payment-side listener exists yet. Mazen must consume it.
9. `InquiryAmountCache` is in-process with a 10-minute TTL. A clustered deployment should replace it with a shared store.
10. NetCo CSV integration was not implemented; it is optional and did not block required work.
11. Docker Compose and `application.yml` were not changed.

---

## 9. Coordination tasks

### Mazen (payment lifecycle)

- Consume `BillerCallbackEvent` and apply the lifecycle transition without importing provider classes.
- Implement unknown-payment retry orchestration at 1, 5, and 15 minutes using `BillerIntegrationService.queryStatus(...)`.
- Keep `BillerPort` unchanged; do not refund on `UNKNOWN` or on a timeout.
- Confirm that `ACCEPTED` remains `SENT_TO_BILLER` until a definitive callback arrives.

### Jana (database foundation)

- Add Flyway/Liquibase dependency/runtime and verify `V8__create_biller_catalog_and_callbacks.sql` executes on SQL Server.
- Coordinate catalog seed data and any future shared-entity changes.
- Confirm the `SERVICE` table name does not conflict with the physical ERD naming in the final merged design.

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
- `src/main/resources/db/migration/V8__create_biller_catalog_and_callbacks.sql`

Tests mirror the same packages under `src/test/java/com/paylink/biller/`.

No files in `com.paylink.payment.*`, Jana's `V1` migration, `application.yml`, or `docker-compose.yml` were modified.
