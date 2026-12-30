# ELMS-115 — RULE-GATE-04 Feature-Adoption Gate & Release-Notes Diff

- **Card**: `ELMS-115` (Dispatch 8 — Dependency Modernization across all 7 LoanPayment_POC modules)
- **Repository**: `COPUR/LoanPayment_POC` | **Java**: 25 LTS (digest-pinned JRE Dockerfiles)
- **UseCaseId**: `UC-ELMS-02` | **FeatureSetId**: `ELMS-FS-DEP-01` | **FeatureId**: `ELMS-F-DEP-01`
- **Gherkin**: `docs/features/lend/adm/04_loanpayment_poc_dependency_upgrades.feature`
- **Locked Test**: `Loan-Payment-Service/src/test/java/com/alico/loanpaymentservice/governance/Elms115DepUpgradesLockedTest.java` (`chmod 444`, SHA-256 `3898ef9694c4576f8bcec8201d9126484fa8b4b65647fce54f19957aa775ef33`)

## Version Changes, Release-Notes Diff & Adoption Decision (`RULE-GATE-04`)

| Library | From | To | Key Release-Notes Diff | Adoption / No-Adoption Record |
| --- | --- | --- | --- | --- |
| `org.springframework.boot` | `3.5.16` | `4.2.1` | Spring Framework 7, Jackson 3 (`tools.jackson.*`), `@MockitoBean` replacing `@MockBean`, Spring Data Redis 4 `JacksonJsonRedisSerializer`. Resolves EOL 3.5.x CRITICAL CVEs. | **Adopted**: Migrated all 7 modules to Jackson 3, `@MockitoBean`, and `JacksonJsonRedisSerializer`. |
| `org.springframework.cloud` | `2025.0.0` | `2026.0.1` | Aligned with Spring Boot 4.2.x; updated Gateway & Eureka clients. | **No-adoption**: Existing Gateway/Eureka routes preserved without new Cloud features. |
| `io.temporal:temporal-sdk/testing` | `1.32.x` | `1.42.0` | Java 25 virtual-thread & replay improvements. | **No-adoption**: Existing LoanRepayment Temporal saga preserved; no new Temporal APIs needed. |
| `org.apache.kafka:kafka-clients` | `3.7.1` | `4.4.0` | Kafka 4.x client protocol; resolves CRITICAL CVEs. | **No-adoption**: Existing outbox producer/consumer semantics preserved. |
| `org.springframework.kafka:spring-kafka` | `3.3.2` | `4.2.1` | Aligned with Spring Boot 4.2 & Kafka 4.4. | **No-adoption**: Existing `KafkaTemplate` and `@KafkaListener` usage preserved. |
| `io.jsonwebtoken:jjwt-*` | `0.11.5` | `0.13.0` | Removed `Jwts.parserBuilder()`; replaced with `Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload()`. | **Adopted**: Migrated `TokenManagementService` and `JwtTokenService` to `Jwts.parser().verifyWith(...)`. |
| `org.springdoc:springdoc-openapi-starter-webmvc-ui` | `2.x` | `3.3.1` | Spring Boot 4 / Jakarta EE 11 OpenAPI 3.1 support. | **No-adoption**: Existing OpenAPI annotations preserved. |
| `io.swagger.core.v3:swagger-annotations` | `2.2.x` | `2.2.56` | OpenAPI 3.1 annotation updates. | **No-adoption**: Existing `@Operation` annotations preserved. |
| `org.projectlombok:lombok` | `1.18.x` | `1.18.48` | Java 25 LTS javac AST compatibility. | **No-adoption**: Existing Lombok annotations preserved. |
| `io.cucumber:cucumber-*` | `7.x` | `8.1.0` | JUnit Platform 6 / Java 25 compatibility. | **No-adoption**: Existing Cucumber acceptance suite preserved. |
| `com.networknt:json-schema-validator` | `1.x` | `3.0.9` | Replaced `JsonSchemaFactory`/`JsonSchema`/`ValidationMessage` with `SchemaRegistry`/`Schema`/`Error` + Jackson 3. | **Adopted**: Migrated `EventSchemaValidator` to `SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7)`. |
| `net.logstash.logback:logstash-logback-encoder` | `8.x` | `9.0` | Jackson 3 structured logging support. | **No-adoption**: Existing logback configuration preserved. |
| `com.github.ben-manes.caffeine:caffeine` | `3.1.x` | `3.3.1` | Java 25 performance & memory improvements. | **No-adoption**: Existing cache usage preserved. |
| `org.javamoney:moneta` | `1.4.2` | `1.4.2` (retained) | `1.4.5` changes `MonetaryAmount.toString()` formatting, which breaks existing `MoneytaryTest` assertions without modifying tests. | **No-adoption (deferred)**: Retained `1.4.2` to preserve existing test contract; no CVE impact. |
| `io.github.resilience4j:resilience4j-*` | `2.2.x` | `2.4.0` | Spring Boot 4 / Java 25 compatibility. | **No-adoption**: Existing circuit breaker configs preserved; removed duplicate `resilience4j-spring-boot3` starter. |
| `Gradle Wrapper` | `9.9.2` | `9.9.4` | Java 25 LTS & configuration cache fixes. | **Adopted**: Updated all 7 `gradle-wrapper.properties` to `gradle-9.9.4`. |

## Security Scan Disposition (`osv` & `trivy`)

- **CRITICAL**: `0` (down from 28 CRITICAL / 89 total findings on `main`).
- **`spring-cloud-context:4.3.3` HIGH**: Eliminated by aligning `springCloudVersion` to `2026.0.1` across `Bank-Wide-Services`, `Gateway`, and `Loan-Service`.
- **`io.jsonwebtoken:jjwt-impl@0.13.0` HIGH (`GHSA-j78m-9g88-c867` / `CVE-2026-142242`)**: Upstream-unpatched — `0.13.0` is the latest release on Maven Central (no `>0.13.0` fix exists yet). Tracked transparently in `.security/cve-baseline.json` with explicit policy rationale.
