# ELMS-108 — LoanPayment_POC Golden Principles v4.0 Conformance Audit Scorecard

- **Card**: `ELMS-108` (Dispatch 1 — Read-Only Audit)
- **Repository**: `COPUR/LoanPayment_POC` | **Baseline SHA**: `1944d9d`
- **UseCaseId**: `UC-ELMS-04` | **FeatureSetId**: `ELMS-FS-GP-01` | **FeatureId**: `ELMS-F-GP-01`
- **Gherkin**: `docs/features/lend/adm/08_loanpayment_poc_golden_principles_audit.feature`
- **WorkflowIdPattern**: `/lend/loanpayment-poc-gp/golden-principles-conformance/mvp-1/lp-gp-audit/v01/audit-scorecard`
- **PR #13 Policy**: Read-only audit; PR #13 (`feat/elms-80-security-hardening`, SHA `9574127`) left untouched; file overlaps documented below.
- **Gate Status**: **RED** (open `BLOCKER` findings present; resolved in Dispatch 2..7).

## 1. Executive Summary & Severity Counts

| Severity | Count | Status |
| --- | ---: | --- |
| **BLOCKER** | 7 | Gate RED (4 outbox relays `RULE-DB-09`, 2 `Double.parseDouble` monetary controllers `RULE-DB-02`, 1 Kafka wildcard `trusted.packages: "*"` `GP-14`) |
| **CRITICAL** | 6 | Scheduled in Fix Areas A, C, D, E, F |
| **STANDARD** | 2 | Scheduled in Fix Areas B, F |
| **TOTAL** | **15** | Mapped across Fix Areas A..F (Dispatch 2..7) |

## 2. Candidate Verification Matrix

| Candidate | Verdict | Finding | Evidence |
| --- | --- | --- | --- |
| `RestDomainPorts` timeouts | **CONFIRMED** | `[CRITICAL][GP-22]` | `Payment-Execution-Service/src/main/java/com/alico/paymentexecution/port/RestDomainPorts.java:20-21` builds `RestClient` with no connect/read timeout factory. |
| Outbox relays (`@Transactional` + Kafka I/O) | **CONFIRMED** | `[BLOCKER][RULE-DB-09]` | All 4 relays hold `@Transactional` open across blocking `kafkaTemplate.send(...).get(5, TimeUnit.SECONDS)`. |
| `JwtTokenService` `aud` claim | **CONFIRMED** | `[CRITICAL][GP-11]` | `Gateway/src/main/java/com/alico/gateway/auth/JwtTokenService.java:75-84,103` neither sets nor validates `aud` (or `iss`). |

## 3. Detailed Findings Scorecard (`[SEVERITY][RULE-ID] file:line`)

### Fix Area A (Dispatch 2) — Transactional Outbox & DB Session Hygiene
- `[BLOCKER][RULE-DB-09]` `Current-Account-Service/src/main/java/com/alico/currentaccount/outbox/CurrentAccountOutboxRelay.java:41,51-52` — `@Transactional` wraps blocking `kafkaTemplate.send(...).get(5, TimeUnit.SECONDS)`, holding DB connections/locks across broker I/O.
- `[BLOCKER][RULE-DB-09]` `Payment-Execution-Service/src/main/java/com/alico/paymentexecution/outbox/PaymentExecutionOutboxRelay.java:41,51-52` — `@Transactional` wraps blocking `kafkaTemplate.send(...).get(5, TimeUnit.SECONDS)`.
- `[BLOCKER][RULE-DB-09]` `Loan-Payment-Service/src/main/java/com/alico/loanpaymentservice/outbox/OutboxPublisher.java:49,60` — `@Transactional` wraps blocking `kafkaTemplate.send(...).get(5, TimeUnit.SECONDS)`.
- `[BLOCKER][RULE-DB-09]` `Loan-Service/src/main/java/com/alico/loanservice/outbox/OutboxPublisher.java:43,53-54` — `@Transactional` wraps blocking `kafkaTemplate.send(...).get(5, TimeUnit.SECONDS)`.
- `[CRITICAL][RULE-DB-13]` `Bank-Wide-Services/src/main/resources/application.yml:14` (and `Current-Account-Service`, `General-Transaction-Services`, `Loan-Payment-Service`, `Loan-Service`, `Payment-Execution-Service` `application.yml`) — `spring.jpa.open-in-view` not explicitly set to `false` (defaults to `true`).

### Fix Area B (Dispatch 3) — Monetary Precision & API Deduplication
- `[BLOCKER][RULE-DB-02]` `Loan-Payment-Service/src/main/java/com/alico/loanpaymentservice/controller/LoanPaymentsController.java:174,195,217` — Uses `Double.parseDouble(...)` for monetary thresholds (`maxTotal`, `maxPay`) instead of `BigDecimal`.
- `[BLOCKER][RULE-DB-02]` `Loan-Payment-Service/src/main/java/com/alico/loanpaymentservice/controller/v1/LoanPaymentsController.java:174,195,217` — Uses `Double.parseDouble(...)` for monetary thresholds (`maxTotal`, `maxPay`) instead of `BigDecimal`.
- `[STANDARD][GP-08]` `Loan-Payment-Service/src/main/java/com/alico/loanpaymentservice/controller/LoanPaymentsController.java:1` — Duplicate unversioned controller alongside `controller/v1/LoanPaymentsController.java`.

### Fix Area C (Dispatch 4) — Outbound HTTP Resilience & Timeouts
- `[CRITICAL][GP-22]` `Payment-Execution-Service/src/main/java/com/alico/paymentexecution/port/RestDomainPorts.java:20-21` — `RestClient.builder().baseUrl(...).build()` lacks explicit connect/read timeouts; `Gateway/src/main/java/com/alico/gateway/auth/client/JWTAuthServiceClient.java:23` and `WebClientConfig.java:14` also omit explicit HTTP client timeouts.

### Fix Area D (Dispatch 5) — Auth, JWT `aud`, Kafka Deserialization & CORS
- `[BLOCKER][GP-14]` `Loan-Service/src/main/resources/application.yml:37` — `spring.json.trusted.packages: "*"` permits unrestricted polymorphic JSON deserialization on Kafka consumers.
- `[CRITICAL][GP-11]` `Gateway/src/main/java/com/alico/gateway/auth/JwtTokenService.java:75-84,103` — Missing `aud` claim issuance and `aud`/`iss` verification in token validation. *(PR #13 overlap)*
- `[CRITICAL][GP-13]` `Gateway/src/main/resources/application.yml:30,37` — Overly permissive CORS `allowedHeaders: "*"` and wildcard origin pattern. *(PR #13 overlap)*

### Fix Area E (Dispatch 6) — Supply Chain & Trivy/OSV CVE Baseline Burn-Down
- `[CRITICAL][GP-34]` `.security/cve-baseline.json:4-7` — 89 pre-existing Trivy/OSV findings (`28 CRITICAL`, `61 HIGH`) across 9+ vulnerable library families (`tomcat-embed-core@10.1.55`, `spring-webflux`/`spring-webmvc@6.2.19`, `spring-boot-autoconfigure@3.5.16`, `netty-handler@4.1.135.Final`, `bcprov-jdk18on@1.80.2`, `httpclient5@5.5.2`, `jackson-databind@2.21.4`, `kafka-clients@3.7.1`, `postgresql@42.7.11`, plus `guava`, `protobuf-java`, `lz4-java`, `snappy-java`, `org.json`), currently grandfathered to `owner: ELMS-80`.

### Fix Area F (Dispatch 7) — Container Hardening & Repo Hygiene
- `[CRITICAL][GP-12]` `Bank-Wide-Services/Dockerfile:2`, `Gateway/Dockerfile:2`, `General-Transaction-Services/Dockerfile:1`, `Loan-Payment-Service/Dockerfile:1`, `Loan-Service/Dockerfile:1` — Missing non-root `USER` directive; `Current-Account-Service` and `Payment-Execution-Service` lack Dockerfiles. *(PR #13 overlap on the 5 existing Dockerfiles)*
- `[STANDARD][GP-18]` `Orange_POC.iml:1`, `.gitpod.yml:1`, `inFlightMongoDBConnectivityActionPlan.md:1` — Stale IDE/workspace and planning artifacts at repository root.

## 4. PR #13 Conflict / Overlap Map (PR #13 Left Untouched)
PR #13 (`feat/elms-80-security-hardening`, SHA `9574127`, 28 files) overlaps with:
- **Fix Area D**: `Gateway/src/main/java/com/alico/gateway/auth/JwtTokenService.java`, `Gateway/src/main/resources/application.yml`
- **Fix Area F**: `Bank-Wide-Services/Dockerfile`, `Gateway/Dockerfile`, `General-Transaction-Services/Dockerfile`, `Loan-Payment-Service/Dockerfile`, `Loan-Service/Dockerfile`

Dispatch 5 and Dispatch 7 MUST rebase after PR #13 merges (or coordinate with `owner`) to avoid merge conflicts.

## 5. Positive Controls Verified on `1944d9d`
- **Java 25 LTS**: Pinned in all 5 Dockerfiles (`eclipse-temurin:25.0.5.1_2-jre-alpine-3.24@sha256:...`).
- **Schema Safety (`RULE-DB-09`)**: `ddl-auto: validate` enforced across all 6 JPA services.
- **Optimistic & Pessimistic Locking (`RULE-DB-12`)**: `@Version` present on `CurrentAccount`, `LoanPaymentArrangement`, `LoanPaymentThreshold`, `LoanAgreement`, `LoanExecution`, `PaymentControlRecord`; `PESSIMISTIC_WRITE` on `CurrentAccountRepository`.
- **Outbox Concurrency (`RULE-DB-03`, `RULE-BIAN-03`)**: `FOR UPDATE SKIP LOCKED` used in all 4 outbox repositories.
- **12-Factor & Identity**: 12-Factor III/IV config (`1944d9d`), Keycloak OAuth 2.1 JWKS (`cd5bdf2`), BIAN Current Account / Payment Execution / Temporal Saga (`1c11b61`), free-only CI gates (`38befbc`).
