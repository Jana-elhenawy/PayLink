# PayLink -- Team AI Prompt Log

**Project:** PayLink -- Bill Payment and Digital Wallet System\
**AI Tool:** ChatGPT (OpenAI)\
**Team Members:** Jana, Mazen, Shrouk, Youssef

> This shared log records prompts supplied in the conversation. Each
> team member should add their own actual prompts and honestly document
> AI answers that were accepted, fixed, or rejected. Do not claim an
> answer was wrong unless it was reviewed and corrected.

------------------------------------------------------------------------

# 1. Mazen -- AI Prompt Records

## Entry 1 -- UML Use Case Diagram

**Date:** 2026-11-25\
**Author:** Mazen\
**Stage:** Phase 1 -- Design\
**Tool and Model:** ChatGPT -- GPT-6

**Prompt:**

I will provide you with my PayLink Software Requirements Specification
(SRS) and project task distribution.

Analyze the documents carefully and generate a complete, professional
UML Use Case Diagram using PlantUML.

Requirements: - Identify all actors from the SRS. - Identify all
functional use cases. - Include primary and secondary actors. - Organize
use cases into logical packages. - Show correct actor-to-use-case
relationships. - Use \<`<include>`{=html}\> and \<`<extend>`{=html}\>
relationships where appropriate. - Include the system boundary named
"PayLink System". - Respect actor permissions and responsibilities. - Do
not invent functionalities or actors. - Do not include implementation
details.

Output: 1. Complete PlantUML source code. 2. Professional UML styling.
3. Clear and readable layout. 4. Ensure the code compiles without syntax
errors.

The final output must be ready to copy and paste into a PlantUML editor.

**Summary of AI Answer:** Generated PlantUML source for the PayLink Use
Case Diagram, including actors, functional use cases, and relationships.

**Verdict:** Review the generated diagram against the SRS and record any
actual corrections or acceptance reason.

## Entry 2 -- Pay a Bill Sequence Diagram (Initial Prompt)

**Date:** 2026-11-25\
**Author:** Mazen\
**Stage:** Phase 1 -- Design\
**Tool and Model:** ChatGPT -- GPT-6

**Prompt:**

I will provide you with my PayLink Software Requirements Specification
(SRS) and project task distribution.

Analyze the documents carefully and generate a professional UML Sequence
Diagram using PlantUML for the use case:

"Pay a Bill from Wallet".

The sequence diagram must cover:

1.  Customer payment request.
2.  Idempotency validation and duplicate request handling.
3.  Biller and input validation.
4.  Fee and total calculation.
5.  Fraud checks (blocked account, limits, velocity).
6.  Wallet balance verification and funds hold.
7.  Payment lifecycle transitions.
8.  Biller integration using Factory and Adapter patterns.
9.  Successful payment handling.
10. Failed payment and refund handling.
11. Unknown payment and timeout handling.
12. Retry mechanism (1, 5, 15 minutes).
13. TopUpNet callback handling.
14. Notifications and audit logging.
15. Reconciliation for unresolved payments.

UML requirements: - Use appropriate actors and participants. - Use
activation bars. - Use alt, opt, and loop fragments. - Show all
important payment state transitions. - Keep the correct chronological
order. - Never automatically refund an Unknown payment. - Treat TopUpNet
ACCEPTED as pending, not Completed. - Follow the exact business rules
and lifecycle transitions in the SRS. - Do not invent requirements.

Output: 1. Complete PlantUML source code. 2. Professional UML styling.
3. Clean, readable and organized diagram. 4. Ensure the code compiles
without syntax errors. 5. Keep the code reasonably compact to avoid
request-size limitations.

The final output must be ready to copy and paste into a PlantUML editor.

**Summary of AI Answer:** Generated an initial sequence-diagram
specification covering the payment workflow, wallet operations, biller
interactions, and payment outcomes.

**Verdict:** Review the initial diagram against the SRS and document any
actual corrections.

## Entry 3 -- Pay a Bill Sequence Diagram (Refined Prompt)

**Date:** 2026-11-25\
**Author:** Mazen\
**Stage:** Phase 1 -- Design / Prompt Refinement\
**Tool and Model:** ChatGPT -- GPT-6

**Prompt:**

Generate a UML Sequence Diagram for PayLink -- Pay a Bill from Wallet.

### 1. Context / Role

You are a Senior Software Engineer and UML Designer specializing in
Software Design and Architecture.

You are working on a software engineering project called PayLink, a
digital wallet and bill payment system.

Your responsibility is to design a professional UML Sequence Diagram
that represents the complete bill payment process according to the
system requirements.

### 2. Task

Analyze the provided Software Requirements Specification (SRS) and
project task distribution carefully.

Create a professional UML Sequence Diagram using PlantUML for the
following use case:

**Pay a Bill from Wallet.**

The diagram must illustrate the complete interaction between the
customer, PayLink internal modules, wallet, external biller, and other
supporting components throughout the payment lifecycle.

### 3. Input

I will provide: - PayLink Software Requirements Specification (SRS). -
Project task distribution document.

Focus on the following functionalities: - Customer payment request. -
Idempotency validation and duplicate request handling. - Biller and
input validation. - Fee and total calculation. - Fraud checks (blocked
account, limits, velocity). - Wallet balance verification and funds
hold. - Payment lifecycle transitions. - Biller integration using
Factory and Adapter patterns. - Successful payment handling. - Failed
payment and refund handling. - Unknown payment and timeout handling. -
Retry mechanism (1, 5, 15 minutes). - TopUpNet callback handling. -
Notifications and audit logging. - Reconciliation for unresolved
payments.

### 4. Constraints

Use only actors, participants, and interactions supported by the SRS.

Follow the correct chronological order of interactions.

Use UML alt, opt, and loop fragments appropriately.

Use activation bars where appropriate.

Show all important payment lifecycle transitions explicitly.

Handle idempotency correctly: - Same key and same request content:
return the original result without creating another payment. - Same key
and different request content: reject the request.

Validate the biller and required inputs before processing payment.

Calculate the service fee and total payment amount.

Perform fraud checks before holding funds.

Include blocked account, single-payment limit, daily payment limit, and
payment velocity checks where supported by the SRS.

Verify the wallet balance and hold the complete amount, including the
service fee, before submitting the payment.

Show the correct payment lifecycle transitions.

Represent the Factory and Adapter patterns in the Biller Integration
component.

Handle all possible biller outcomes: - Successful payment: transition to
Completed. - Definite refusal: transition to Failed, release held funds,
then transition to Refunded. - Timeout or uncertain response: transition
to Unknown.

Never automatically refund an Unknown payment because of a timeout.

Keep funds held while the payment remains Unknown.

Include the scheduled retries after 1, 5, and 15 minutes.

Treat TopUpNet ACCEPTED as pending, not Completed.

Handle authenticated TopUpNet callbacks and prevent duplicate callback
processing.

Include audit logging for important financial operations and state
transitions.

Include reconciliation for unresolved payments.

Do not record fee income or agent commission for failed payments.

Do not invent requirements, participants, business rules, or unsupported
interactions.

Do not confuse Failed, Refunded, Completed, and Unknown states.

Keep the diagram reasonably compact to avoid PlantUML server
request-size limitations.

### 5. Expected Output

Provide: - A short explanation of the payment workflow. - A list of all
participants and their responsibilities. - Complete PlantUML source code
for the Pay a Bill from Wallet Sequence Diagram.

### Diagram Design Requirements

-   Use a professional UML Sequence Diagram layout.
-   Place actors and participants horizontally at the top.
-   Use dashed vertical lifelines.
-   Use autonumber for numbered messages.
-   Use clear alt, opt, and loop fragments.
-   Use activation bars to represent processing.
-   Organize the workflow into logical sections, such as Payment Request
    and Validation, Fraud Checks and Wallet Reservation, Biller Payment
    Processing, Payment Result Handling, and Unknown Payment Resolution.
-   Use a clearly named system boundary: PayLink System.
-   Use a clean black-and-white or subtle grey-and-navy theme.
-   Avoid unnecessary yellow notes and excessive colors.
-   Maintain proper spacing and readable message descriptions.
-   Use professional UML styling similar to a university-level Software
    Engineering project.
-   Ensure the code is syntactically correct and compatible with
    PlantUML.
-   Keep the final code ready to copy and paste into a PlantUML editor.

**Important:** The provided SRS is the primary source of truth. Follow
its exact business rules, payment lifecycle transitions, and acceptance
criteria. If a requirement is unclear or missing, explain the ambiguity
instead of inventing a solution.

**Summary of AI Answer:** Produced a more detailed sequence-diagram
specification with explicit idempotency conditions, payment outcomes,
wallet holds, retry scheduling, callbacks, and reconciliation.

**Verdict:** Review the generated diagram and record the actual
corrections made after comparing it with the SRS.

------------------------------------------------------------------------

# 2. Jana -- AI Prompt Records

**Assigned responsibilities:** Requirements documentation; GitHub
repository management; Docker and Docker Compose; GitHub Actions CI/CD;
Refund a Failed Payment Sequence Diagram; ElectroCo integration;
reconciliation and integration.

## Entry 4 -- SRS Creation Prompt

**Date:** To be completed\
**Author:** Jana\
**Stage:** Phase 1 -- Requirements Analysis and Documentation\
**Tool and Model:** ChatGPT -- model to be confirmed

**Prompt (as provided):**

Role: Senior Business Analyst & Software Requirements Engineer.

Act as a senior Business Analyst, Product Owner, and Software Requirements Engineer with experience documenting financial systems, digital wallets, payment processing platforms, and enterprise backend applications.

I am working on a university year-work project called PayLink. The official PayLink Year Work Project -- Student Brief is the primary source of truth. Carefully analyze the entire brief, especially Sections 2, 3, 4, and 6, before writing.

Create a complete, professional, implementation-ready Software Requirements Specification (SRS) for the entire PayLink project, and provide two synchronized deliverables: a professionally formatted PDF and a complete Markdown version suitable for `/docs/requirements.md`.

The SRS must cover the complete project, including both phases, and preserve the brief's scope, business rules, payment lifecycle, biller integrations, functional requirements, non-functional requirements, and Phase 1 deliverables.

Use this structure:
1. Introduction.
2. Problem Summary, written in original wording.
3. Stakeholders and their responsibilities, goals, expectations, and interactions.
4. System Scope and Major Modules: Accounts and Wallet, Biller Catalog, Payment Processing, Biller Integration, Fees and Commissions, Notifications, Fraud Checks, and Reconciliation.
5. Functional Requirements and User Stories: at least 25 detailed stories, preferably covering all 28 original FRs, each with ID, related requirement, title, original priority, user story, and testable Given/When/Then acceptance criteria. Include negative cases and edge cases.
6. Business Rules, preserving all fixed values and identifying configurable values.
7. Payment Lifecycle and State Management, documenting all states and permitted transitions exactly as specified.
8. Biller Integration Requirements, including ElectroCo REST/JSON, AquaCo SOAP-style XML, TopUpNet asynchronous callbacks, optional NetCo CSV batch processing, and the Phase 2 ElectroCo API v2 change.
9. At least six measurable NFRs using the quality targets in the Student Brief.
10. All eight hard cases, with expected behavior, requirements, financial impact/state, and automated verification.
11. Assumptions, Questions, Ambiguities, and Decisions, with proposed decisions, rationale, implementation impact, and honest status; never claim stakeholder confirmation that was not received.
12. Requirement Traceability Matrix linking all FRs, stories, priorities, modules, acceptance criteria, and NFR verification.
13. Out of Scope, distinguishing Phase 1, Phase 2, optional capabilities, and unspecified features.

Preserve all 28 original FR identifiers and priorities. Use only Must, Should, and Could. Do not downgrade Must requirements. Preserve the specified account limits, payment limits, fees, commissions, velocity rule, timeout, retry schedule, notification retries, and exact-decimal financial calculations. Do not change the payment state machine or automatically refund Unknown payments. Keep implementation details such as database schemas, class names, endpoints, and design patterns out unless they directly clarify a requirement.

The document must use formal, clear, testable language, consistent IDs, readable tables, section numbering, a table of contents, title/version/status/preparation date, and professional academic formatting.

Before delivery, validate coverage of all 28 FRs, at least 25 user stories, Given/When/Then criteria for every story, priorities, NFRs, business rules, payment states, all eight hard cases, ambiguity records, traceability, and PDF/Markdown consistency. Provide a completion report with file names, story and priority counts, NFR and ambiguity counts, unresolved questions, and deviations or limitations.

Do not generate design diagrams in this task. The Student Brief is authoritative; do not invent facts or present assumptions as confirmed.

**Summary of AI Answer:**\
The prompt requests a full PayLink SRS package in PDF and Markdown, structured around the official brief, with functional and non-functional requirements, user stories, business rules, payment lifecycle, integrations, hard cases, ambiguity decisions, and traceability. The actual generated files and their contents should be reviewed before recording detailed results.

**Verdict (accepted, fixed, rejected) and why:**\
To be completed after comparing the generated SRS with the Student Brief and checking requirement coverage, correctness, and synchronization.

## Entry 5 -- SRS Review, Corrections, and PDF Visual Redesign

**Date:** To be completed\
**Author:** Jana\
**Stage:** Requirements Review / Quality Assurance / Documentation Redesign\
**Tool and Model:** ChatGPT -- model to be confirmed

**Prompt (as provided):**

Act as a Senior Business Analyst, Software Architect, Technical Documentation Specialist, and Professional Report Designer.

Review the current PayLink SRS in PDF and Markdown formats together with the original university assignment brief. The SRS represents the entire PayLink project, not Phase 1 only. Preserve valid requirements, Phase 2 scope, implementation constraints, original FR identifiers and priorities, traceability, business rules, hard cases, assumptions, and technical details. Do not rewrite from scratch or remove valid content.

Make the following controlled corrections:

- **NFR-10 -- Deployability:** Separate the Phase 1 requirement (a clean clone starts the empty application and database with Docker Compose; CI builds, lints, and runs at least one test) from the Phase 2 requirement (Docker Compose starts the working application, database, and mock billers with a successful health check). Retain both as project requirements at their respective stages.
- **NFR-07 -- Responsiveness Under Biller Timeout:** State that the live biller timeout is 10 seconds, the payment becomes Unknown at timeout, and the customer receives a processing response within 12 seconds of the original request. Do not wait beyond the live timeout for a delayed biller response.
- **AC-25.5 -- Audit Log and Ledger Relationship:** Require an audit record for every financial operation; link each ledger entry to its financial operation and audit reference; ensure each ledger entry has a corresponding audit record; commit audit records and ledger entries consistently with the financial operation; and ensure failed or rolled-back operations do not falsely report money movement. Do not require equal counts or a one-to-one relationship unless the accounting design supports it.
- **US-27 -- Completed Payment Refunds:** Examine refund amount, initial funding source, reversal of PayLink fee income, reversal of agent commission, and unrecovered biller funds. Preserve Completed as the original payment state and track the refund separately. Keep unresolved financial policy decisions explicitly marked as assumptions or requiring instructor confirmation.
- **NFR-09 -- Access Control:** Explicitly cover customer-to-customer data isolation, customer access only to their own wallets/transactions/refund requests, role-limited agent operations, restricted support and administrator permissions, and denial of unauthorized access. Add measurable acceptance criteria and verification methods.

Review all 36 ambiguity and decision records, not only those already flagged. For every record, preserve the original question and reason, assess whether it is unresolved, determine whether the brief or existing requirements support a team decision, identify any need for instructor confirmation, and document the proposed decision, rationale, system impact, and correct status. Use only: Confirmed by Brief, Team Decision, or Requires Instructor Confirmation. Never claim an instructor response that was not received. Pay particular attention to AMB-05/06 (agent funding and authorization), AMB-22 (TopUpNet callback waiting period), AMB-23 (Unknown payment resolution after retries), AMB-27 (settlement format and cut-off), and AMB-28 (Completed-payment refunds). Recalculate Section 11.3 counts and update Section 11.4 questions.

Perform a full consistency review across business rules, acceptance criteria, story mappings, priorities, payment states, Failed/Refunded/Unknown handling, fees and commissions, daily limits and refunds, authorization, validation, retry timing, assumptions, and Phase 1/Phase 2 scope. Correct issues only where the brief supports a clear correction; otherwise document a proposed decision rather than inventing a rule. Recheck coverage and traceability.

Redesign the PDF using only white, black, and beige. Use a modern, readable, non-condensed sans-serif font with comfortable line spacing; a clean cover; improved contents page; consistent numbering and heading hierarchy; beige table headers and subtle separators; readable tables; consistent margins, headers, footers, and page numbers; and careful page breaks. Keep all technical information and synchronize the PDF with `requirements.md`.

Deliver:
1. Updated complete `requirements.md`.
2. Updated professionally redesigned `requirements.pdf`.
3. Concise change log.
4. List of ambiguity records whose statuses changed and reasons.
5. Remaining instructor-confirmation questions.
6. Issues that cannot be resolved without external confirmation.

Before delivery, compare against the original brief and verify all 28 FRs, Given/When/Then criteria for all stories, at least six measurable NFRs, all business rules, all eight hard cases, all 36 ambiguity records, decision-status counts, traceability, and PDF/Markdown consistency. Do not start by rewriting the whole document.

**Summary of AI Answer:**\
The prompt requests a controlled SRS audit and correction, including five specified requirement fixes, a review of all 36 ambiguity records, a cross-document consistency and traceability check, and a coordinated PDF visual redesign. The actual corrections, status changes, and validation results must be recorded only after inspecting the revised documents.

**Verdict (accepted, fixed, rejected) and why:**\
To be completed after reviewing the revised SRS, its change log, all ambiguity decisions, and the synchronized PDF/Markdown outputs.

------------------------------------------------------------------------

# 3. Shrouk -- AI Prompt Records

**Assigned responsibilities:** Domain Class Diagram; Payment State
Diagram; database design and ERD coordination; Accounts and Wallet; Fees
Calculation; AquaCo integration; reconciliation.

## Entry 6 -- Professional Domain Class Diagram Covering the Whole Project

**Date:** To be completed\
**Author:** Shrouk\
**Stage:** Phase 1 -- Design / Domain Modeling\
**Tool and Model:** ChatGPT -- GPT-6

**Prompt (as provided):**

CAN YOU HELP ME MAKING A PROFFESSIONAL DOMAIN CLASS DIAGRAM THAT COVER
ALL THE PROJECT WITH CODE PLANTUML act as analyst

**Summary of AI Answer:**\
\[Describe the generated domain class diagram and the main classes and
relationships after reviewing the actual answer.\]

**Verdict (accepted, fixed, rejected) and why:**\
\[Record whether the diagram covered the project domain correctly and
list any changes made.\]

## Entry 7 -- Domain Class Diagram Scope and Analysis

**Date:** To be completed\
**Author:** Shrouk\
**Stage:** Phase 1 -- Design / Requirements Analysis\
**Tool and Model:** ChatGPT -- GPT-6

**Prompt (as provided):**

i want it cover all project and act as an analyst to do that

**Summary of AI Answer:**\
\[Describe how the AI analyzed the project scope and expanded or refined
the domain model.\]

**Verdict (accepted, fixed, rejected) and why:**\
\[Record whether the resulting model covered the required project scope
without inventing unsupported domain concepts.\]

## Entry 8 -- Domain Class Diagram Layout Refinement

**Date:** To be completed\
**Author:** Shrouk\
**Stage:** Phase 1 -- Design / Diagram Refinement\
**Tool and Model:** ChatGPT -- GPT-6

**Prompt (as provided):**

can u make it not vertical cause the png not appear well

**Summary of AI Answer:**\
\[Describe the layout changes made to improve the diagram's PNG
readability, such as using a horizontal or left-to-right layout.\]

**Verdict (accepted, fixed, rejected) and why:**\
\[Record whether the new layout rendered clearly and remained
readable.\]

## Entry 8a -- Phase 2 Verification, Fixes, and PR Preparation

**Date:** 2026-12-18\
**Author:** Shrouk\
**Stage:** Phase 2 -- Verification, Bug Fixes, and PR Preparation\
**Tool and Model:** Antigravity -- Gemini 4 Hydrogen (Medium)

**Prompt (as provided):**

```text
My branch is: rebuild-paylink-commits

Task: Verify my modules against the Phase 2 requirements below, compare each requirement with the CURRENT code and tests, implement only what is missing, and prepare a PR from a separate feature branch into main. Do NOT assume anything is done: check the code and tests for every point.

## My scope (strict)
Notifications (delivery + retries), Audit (log, role guard, audit API), event consumers for Notifications and Audit, Support (payment search and payment history), Admin account block/unblock, my tests, my documentation, my section of docs/Prompt_Log.md, and my own Flyway migrations. Find my exact files with `git diff --name-only origin/main...rebuild-paylink-commits`.

## Branch rules (updated)
1. Run `git branch --show-current` and `git status`. Confirm I am on `rebuild-paylink-commits`. If there are uncommitted changes, list them and stop and ask me.
2. Create ONE new feature branch off `rebuild-paylink-commits` named `feature/phase2-notifications-audit-support-admin`. Work and commit only there.
3. You may push ONLY this new feature branch (`git push -u origin feature/phase2-notifications-audit-support-admin`). Never push, switch to, merge, rebase onto, reset to, or modify main or any teammate's branch. Never force-push.
4. Open a PR from the feature branch into `main` using `gh pr create` if the gh CLI is available and authenticated. If not, do not try workarounds: print the exact PR title and body in the final report so I can paste it.
5. Note in the PR body: this branch includes the commits of my open PR (rebuild-paylink-commits -> main) because the work builds on them; list which commits are new in this branch (`git log rebuild-paylink-commits..HEAD --oneline`).
6. Ignore the untracked .vs/ folder. Never add it. Never use `git add .`; stage files by name.

## HARD RULES
- Do NOT edit any teammate's file (Payment Processing, Wallet, Biller Adapter, Reconciliation, shared entities, shared events, shared config, shared migrations, other modules' tests). Not even small fixes.
- Shared event contracts (names and payloads) must NOT be changed. If something does not match what the payment module publishes, report it under "Needs coordination with Mazen/Amgad" with the exact proposed change. Do not change it.
- Never weaken, skip, delete, or @Disabled a test to make it green.
- No @SuppressWarnings to hide warnings. No hardcoded secrets. Money is BigDecimal / DECIMAL(18,2). IDs follow the standards (INT internal, UUID financial).
- If something shared is missing, use a workaround inside my own module and list it for approval.

## Requirements to verify and complete (for EACH one: find the code, find the tests, state SATISFIED or MISSING, then fix what is missing)

1. Notifications triggered by events
   - Payment success and failure notifications are triggered through domain/application events (PaymentCompletedEvent, PaymentFailedEvent, PaymentRefundedEvent).
   - Compare my event names and payloads with what the payment module actually defines and publishes (check the event classes and grep for publishEvent / ApplicationEventPublisher in PaymentService, recovery, callback and ReconciliationService). Report every mismatch and every place where the event is defined but never published. Do not edit their files.
   - Notification listener runs AFTER_COMMIT; Audit listener runs inside the transaction (ADR-001, ADR-002).

2. Notification retries
   - Max 3 delivery attempts total. Verify the implementation: attempt counting, delay/backoff if any, stop on success, final FAILED status recorded and logged, no infinite retries, no off-by-one (3 attempts, not 4).
   - Provider exceptions (timeouts, 5xx, runtime errors) are caught and handled; a notification failure never rolls back or fails the payment; the failure never leaks to the payment caller.

3. Support
   - Payment search: filters, pagination (and fix any null-safety issue), input validation, correct returned fields, DTOs only (no entity leaks), no sensitive data exposed.
   - Payment history: verify it exists and returns correct information. If it is missing, implement it inside my Support module following the existing hexagonal/adapter style, with DTOs, Swagger annotations and tests.
   - Access restrictions: only the required roles (verify against the SRS and existing @RequireRole usage); 401/403 behavior tested.

4. Administration
   - Account block/unblock: role/authorization checks (currently @RequireRole SUPPORT per SRS US-21 / AC-21.5; keep it unless the SRS says otherwise), idempotency, correct status codes, blocked account behavior, and that each action is audited. Tests for authorized, unauthorized and forbidden cases.

5. Audit log
   - Relevant actions and changes are recorded and traceable: payment completed/failed/refunded, reconciliation discrepancy, account block/unblock, and any Support/Admin sensitive action. Each record has who/what/when/entity id/old->new value where applicable, append-only (no update/delete paths), role-guarded read API.
   - Audit rows roll back with the transaction. Tests for each important operation.

6. Prompt Log (docs/Prompt_Log.md)
   - Read it fully first. Continue on top of what exists. Keep structure, numbering and format. Do not touch other people's sections.
   - Add entries ONLY in the Shrouk section, after the last entry, for the real prompt I sent you now (verbatim), the tool/model, a summary of the real output, and an honest verdict: Accepted / Modified / Rejected with the reason, or "Pending review by Shrouk" if unsure.
   - Do not invent prompts or outputs. Do not add generic examples. Check the existing Shrouk entries for placeholders, vague text or fabricated-looking content and list those lines in the report for me to fix; do not rewrite my earlier entries.

7. Tests
   - Unit + integration tests must cover: notification events and retries, Support search and history, administration actions, audit records. Find gaps, add the missing tests, and keep existing tests unchanged.

8. HC-5: SMS / notification provider outage
   - Search the code and tests for HC-5 (and "outage", "provider down", "SMS"). Verify an automated test exists that simulates a total provider outage and demonstrates: exactly 3 attempts, then status FAILED, failure recorded/logged, payment stays committed (no rollback), no exception propagates to the payment flow, and an audit/notification-failure record exists if the design requires it.
   - If it is missing or weak, add it (integration level, deterministic, no real sleeping: use an injectable clock/scheduler or a zero-delay test config). Name the test so HC-5 is searchable (e.g. a @DisplayName containing "HC-5").
   - Also cover: provider recovers on attempt 2 or 3 -> stops retrying and status is SENT.

9. Pending Qodana warning
   - "Nullability and data flow problems": `Argument pageable might be null` in src/main/java/com/paylink/support/adapter/JdbcSupportPaymentLookupAdapter.java:156. Fix the root cause (explicit contract / requireNonNull or safe default), no suppression, no behavior change, and add a test.

## Verification (mandatory)
1. `mvn -B clean verify` (Spotless, Flyway + Hibernate validate, JaCoCo, all tests). Fix failures in my scope and re-run until green. Report failures outside my scope; do not fix them.
2. If the app cannot start with `mvn spring-boot:run`, find the real root cause (APPLICATION FAILED TO START / Caused by). If it is environmental (SQL Server not running, credentials, port, missing env variable), do not change code: tell me exactly what to start or set.
3. Check Swagger via the existing OpenApiDocumentationTest (and live if the app can start): groups Audit, Admin, Support, Notifications show my endpoints, including the new history endpoint if added.
4. Run `git status` and `git diff --stat origin/main...HEAD` and confirm every changed file is inside my scope.

## Commits
Make small, clear commits on the feature branch (Conventional Commits style, e.g. feat(support): ..., test(notifications): ..., docs: ...). Do not mention AI tools in commit messages.

## PR body (must include)
- Requirements table: # | Requirement | Status before (Already satisfied / Missing / Partial) | What I changed | Files | Tests.
- The EXACT test results: command run, tests run / failures / errors / skipped, Spotless result, build result (copy from the real output, no rounding or invention).
- Which requirements were already satisfied vs which ones were changed.
- "Needs coordination with Mazen/Amgad": event contract mismatches, missing publishers in PaymentService / ReconciliationService, Integer paymentId vs UUID question.
- Statement that no teammate file and no shared event contract was modified.

## Final report to me
- Requirement-by-requirement status (satisfied / changed / blocked) with evidence (file:line and test names).
- Test results with exact commands and counts.
- Branch name, commits list, PR URL (or the PR title and body to paste).
- Items needing Mazen/Amgad decisions.
- Prompt_Log lines added and any suspicious existing lines I should fix.
- Anything you could not verify, with the reason.
```

**Summary of AI Answer:**\
Verified all 9 Phase 2 requirements against the current code and tests on `feature/phase2-notifications-audit-support-admin`:
- Confirmed Notifications, Audit, Support, and Admin implementations and event wiring (`NotificationEventListener` `AFTER_COMMIT`, `AuditEventListener` synchronous `@EventListener`, `JdbcSupportPaymentLookupAdapter`, `AdminAccountBlockController`, `AuditController`), and documented SRS alignment (AC-23.1/23.2/BR-13 specify 1 initial + 3 retries = 4 total attempts and `UNDELIVERED` status; US-21/AC-21.5 specifies `SUPPORT` role).
- Fixed the Qodana nullability contract in `JdbcSupportPaymentLookupAdapter` using `Objects.requireNonNullElseGet(pageable, Pageable::unpaged)` and `Objects.requireNonNull(pageable, ...)`.
- Added searchable `@DisplayName("HC-5: ...")` annotations and a 3rd-attempt SMS recovery test in `Hc5SmsOutageIntegrationTest`.
- Added `FINANCE` to 403 `ACCESS_DENIED` parameterized tests in `SupportPaymentControllerTest`, `AdminAccountBlockControllerTest`, and `SupportNotificationControllerTest`.
- Verified `mvn -B clean verify` (Spotless, Flyway + Hibernate validate, JaCoCo, unit + Testcontainers integration tests) and `OpenApiDocumentationTest`.

**Verdict (accepted, fixed, rejected) and why:**\
Pending review by Shrouk.

------------------------------------------------------------------------

# 4. Youssef -- AI Prompt Records

**Assigned responsibilities:** Requirements review; diagram consistency
review; Biller Catalog; Notifications; TopUpNet integration; unit
testing and technical documentation.

## Entry 9 -- Payment State Machine Diagram

**Author:** Youssef\
**Stage:** Phase 1 -- UML Design / Payment Lifecycle Modeling\
**Tool and Model:** ChatGPT -- model to be confirmed

**Prompt (as provided):**

Act as a senior business analyst. I have uploaded the Software Requirements Specification (SRS) / Requirement Document for my project.

Create a complete and accurate UML Payment State Machine Diagram based strictly on the uploaded document. Read the entire SRS and identify payment-related requirements, lifecycle states, events, conditions, transitions, final states, and any specified interactions with other components. Do not invent functionality, states, events, or business rules. Explicitly mention anything unclear or missing.

The diagram must include the UML initial state, all supported payment states, transitions, triggers, guard conditions and actions where specified, and correct final-state notation. Consider initiation, processing, success, failure, cancellation, pending status, and refunds only when supported by the SRS. Use rounded state rectangles and correctly labeled transitions in the form `event [condition] / action`. Avoid unreachable states and invalid transitions.

Provide:
- A clean, professional, readable state diagram.
- Complete PlantUML source code.
- An SRS traceability table mapping each state and transition to its actual requirement ID or section, with an explanation.
- Documentation of potential diagram errors, unsupported states/transitions, corrections, and how the result complies with the SRS. Do not claim an actual AI error unless an incorrect initial diagram was generated.
- A validation checklist covering SRS support, transition validity, UML notation, completeness, and consistency between representations.

Prioritize correctness and consistency with the SRS over complexity. Do not assume standard payment-system behavior unless explicitly required.

**Summary of AI Answer:**\
To be completed after reviewing the generated state diagram and comparing every state and transition with the uploaded SRS.

**Verdict (accepted, fixed, rejected) and why:**\
To be completed after validating the diagram against the SRS.

## Entry 10 -- Payment State Diagram Output Format

**Author:** Youssef\
**Stage:** UML Design / Diagram Output Refinement\
**Tool and Model:** ChatGPT -- model to be confirmed

**Prompt (as provided):**

Just plant uml no need for mermaid

**Summary of AI Answer:**\
This follow-up narrows the requested diagram source output to PlantUML only; Mermaid source code is not required.

**Verdict (accepted, fixed, rejected) and why:**\
To be completed after checking that the delivered PlantUML source renders correctly and matches the state diagram.

## Entry 11 -- Initial Database ERD Request

**Author:** Youssef\
**Stage:** Database Design / ERD Modeling\
**Tool and Model:** ChatGPT -- model to be confirmed

**Prompt (as provided):**

now I need ERD for database

**Summary of AI Answer:**\
The user requested an Entity Relationship Diagram for the project's database. The specific generated entities, attributes, and relationships should be reviewed against the SRS before documenting the answer.

**Verdict (accepted, fixed, rejected) and why:**\
To be completed after reviewing the generated ERD against the SRS and database requirements.

## Entry 12 -- ERD Syntax Error and Reference Guidance

**Author:** Youssef\
**Stage:** Database Design / ERD Correction\
**Tool and Model:** ChatGPT -- model to be confirmed

**Prompt / context (as provided):**

PlantUML version 1.2026.9beta4/87fe16c [2026-09-25 19:18:22 UTC]

The generated ERD source produced a syntax error around the relationship declarations, including lines such as:

`User ||--o Wallet: owns`\
`Wallet -- LedgerAccount: represented_by`\
`LedgerAccount ||--0{ LedgerEntry: records`\
`Biller ||--0{ Service: provides`\
`Service ||--0{ InputField: requires`\
`Service ||--0 { FeeRule: uses`\
`Service ||--0 { Promotion: may_have`\
`User ||--o{ Payment: customer`\
`Wallet ||--0{ Payment: pays_from`\
`Service ||--0{ Payment: selected_for`\
`User |o--o { Payment: agent_submits`\
`Terminal |0--0{ Payment: used_for`\
`Payment ||--o { StateHistory: has_history`\
`User ||--o{ RequestKey: submits`\
`Payment o|--o RequestKey: original result`

The renderer reported: `Syntax Error? (Assumed diagram type: class)`.

Take this as a guide to do the ERD.

**Summary of AI Answer:**\
The follow-up supplied the PlantUML rendering error and relationship examples as context for correcting the ERD syntax and using the supplied diagram as a guide.

**Verdict (accepted, fixed, rejected) and why:**\
To be completed after testing the corrected ERD source in the specified PlantUML renderer.

## Entry 13 -- Request for PlantUML ER Diagram Code

**Author:** Youssef\
**Stage:** Database Design / ERD Source Generation\
**Tool and Model:** ChatGPT -- model to be confirmed

**Prompt (as provided):**

ok give me code of ER diagram for database using given photo as a guide

**Summary of AI Answer:**\
The user requested copyable PlantUML ER diagram code, using the supplied photo as a visual/reference guide. The resulting entities and relationships need SRS-based review.

**Verdict (accepted, fixed, rejected) and why:**\
To be completed after rendering the code and checking that the model is supported by the project requirements.

## Entry 14 -- ERD Simplification

**Author:** Youssef\
**Stage:** Database Design / Diagram Refinement\
**Tool and Model:** ChatGPT -- model to be confirmed

**Prompt (as provided):**

can u make it simpler please

**Summary of AI Answer:**\
The user requested a simpler version of the ERD. Any simplification should retain the essential entities, keys, and relationships required by the database scope.

**Verdict (accepted, fixed, rejected) and why:**\
To be completed after checking that the simplified ERD remains complete enough for the intended database design.

## Entry 15 -- Physical ERD

**Author:** Youssef\
**Stage:** Database Design / Physical Data Modeling\
**Tool and Model:** ChatGPT -- model to be confirmed

**Prompt (as provided):**

implement it as a physical erd as well

**Summary of AI Answer:**\
The user requested a physical ERD version in addition to the earlier ERD. The physical model should be reviewed for implementation-level details and consistency with the approved logical model and SRS.

**Verdict (accepted, fixed, rejected) and why:**\
To be completed after reviewing the physical ERD's tables, columns, data types, primary keys, foreign keys, and constraints.

------------------------------------------------------------------------

------------------------------------------------------------------------

# 5. Shared Team AI Evaluation

  -----------------------------------------------------------------------
  Evaluation area                     Team responsibility
  ----------------------------------- -----------------------------------
  Requirements                        Review AI-generated requirements
                                      against the SRS

  UML diagrams                        Check actors, relationships,
                                      states, and interactions

  Database                            Validate entities, attributes, and
                                      relationships

  Development                         Review AI-generated code before
                                      integration

  Design patterns                     Evaluate whether suggested patterns
                                      fit the problem

  Testing                             Verify generated test cases against
                                      acceptance criteria

  DevOps                              Test Docker and CI/CD
                                      configurations

  Documentation                       Review AI-generated documentation
  -----------------------------------------------------------------------

------------------------------------------------------------------------

# 6. Lessons Learned

AI helped the team accelerate requirements analysis, UML design,
software architecture, development, and DevOps preparation.

However, AI-generated outputs must not be accepted without review.

Each team member is responsible for: 1. Providing clear and structured
prompts. 2. Comparing AI outputs against the SRS. 3. Identifying
incorrect or unnecessary suggestions. 4. Improving prompts when the
first answer is inadequate. 5. Testing generated code and diagrams. 6.
Documenting whether the answer was accepted, fixed, or rejected.

**Recordkeeping note:** The prompts in this document are included as
supplied in the conversation. Each member should add their own actual
prompts and honestly document rejected or corrected AI suggestions. Do
not treat an unverified prompt as evidence of an AI mistake.
