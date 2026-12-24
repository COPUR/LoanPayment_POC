package com.alico.loanpaymentservice.governance;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class Elms78PostgresFlywayContractTest {

    private static final Map<String, String> SERVICE_SCHEMAS = Map.of(
            "Bank-Wide-Services", "bank_wide",
            "Loan-Service", "loan_service",
            "Loan-Payment-Service", "loan_payment",
            "General-Transaction-Services", "general_tx"
    );

    @Test
    void allJpaServicesMustUsePostgresFlywayTestcontainersWithDedicatedSchemaAndZeroH2() throws IOException {
        Path root = locateRepoRoot();

        for (Map.Entry<String, String> entry : SERVICE_SCHEMAS.entrySet()) {
            String module = entry.getKey();
            String schema = entry.getValue();

            String gradle = Files.readString(root.resolve(module).resolve("build.gradle"));
            assertThat(gradle)
                    .as("%s/build.gradle must remove H2 and wire PostgreSQL + Flyway + Testcontainers", module)
                    .doesNotContain("com.h2database:h2")
                    .contains("org.postgresql:postgresql")
                    .contains("org.flywaydb:flyway-core")
                    .contains("org.flywaydb:flyway-database-postgresql")
                    .contains("org.testcontainers:postgresql");

            String appYml = Files.readString(root.resolve(module).resolve("src/main/resources/application.yml"));
            assertThat(appYml)
                    .as("%s/application.yml must target PostgreSQL + Flyway schema %s with ddl-auto validate and zero H2", module, schema)
                    .doesNotContain("jdbc:h2:")
                    .doesNotContain("org.h2.Driver")
                    .doesNotContain("h2-console")
                    .contains("org.postgresql.Driver")
                    .contains("validate")
                    .contains(schema);

            Path migration = root.resolve(module).resolve("src/main/resources/db/migration/V1__init.sql");
            assertThat(Files.exists(migration))
                    .as("%s must provide Flyway V1__init.sql", module)
                    .isTrue();
        }

        String compose = Files.readString(root.resolve("docker-compose.yml"));
        assertThat(compose)
                .as("docker-compose.yml must define digest-pinned PostgreSQL backing service with fail-fast secret binding")
                .contains("postgres:")
                .contains("@sha256:")
                .contains("${POSTGRES_DB:-")
                .contains("${POSTGRES_USER:-")
                .contains("${POSTGRES_PASSWORD:?")
                .doesNotContain("${POSTGRES_DB:loanpayment}")
                .doesNotContain("${POSTGRES_USER:loanpayment}")
                .doesNotContain("${POSTGRES_PASSWORD:loanpayment}")
                .doesNotContain("${POSTGRES_PASSWORD:-loanpayment}");

        String workflow = Files.readString(root.resolve(".github/workflows/required-gates.yml"));
        assertThat(workflow)
                .as("required-gates.yml must enforce ci/coverage LINE >= 0.85 per module and bundle-wide without excludes")
                .contains("name: ci/coverage")
                .contains("0.85")
                .contains("./gradlew --no-daemon check")
                .contains("BUNDLE-WIDE");
    }

    private static Path locateRepoRoot() {
        for (Path candidate : List.of(Path.of("."), Path.of(".."), Path.of("../.."))) {
            Path resolved = candidate.toAbsolutePath().normalize();
            if (Files.exists(resolved.resolve("ReadMe.md"))) {
                return resolved;
            }
        }
        throw new IllegalStateException("Repository root not found");
    }
}
