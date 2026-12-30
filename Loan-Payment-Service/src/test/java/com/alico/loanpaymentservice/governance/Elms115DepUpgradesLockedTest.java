package com.alico.loanpaymentservice.governance;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Locked governance test for ELMS-115 (Dispatch 8: Spring Boot 4.2.1 & full dependency modernization).
 * Committed read-only (chmod 444) before any upgrade; never edited afterwards.
 */
class Elms115DepUpgradesLockedTest {

    private static final List<String> MODULES = List.of(
            "Bank-Wide-Services",
            "Current-Account-Service",
            "Gateway",
            "General-Transaction-Services",
            "Loan-Payment-Service",
            "Loan-Service",
            "Payment-Execution-Service"
    );

    private static Path repoRoot() {
        Path cwd = Path.of("").toAbsolutePath();
        if (Files.exists(cwd.resolve("Bank-Wide-Services"))) {
            return cwd;
        }
        return cwd.getParent();
    }

    @Test
    void allSevenModulesDeclareSpringBoot421AndGradle994() throws Exception {
        Path root = repoRoot();
        for (String mod : MODULES) {
            String buildGradle = Files.readString(root.resolve(mod + "/build.gradle"));
            assertThat(buildGradle)
                    .as("%s must declare Spring Boot 4.2.1", mod)
                    .contains("id 'org.springframework.boot' version '4.2.1'");

            String wrapper = Files.readString(root.resolve(mod + "/gradle/wrapper/gradle-wrapper.properties"));
            assertThat(wrapper)
                    .as("%s must use Gradle wrapper 9.9.4", mod)
                    .contains("gradle-9.9.4");
        }
    }

    @Test
    void cveBaselineHasZeroCriticalFindingsAndAdoptionGateExists() throws Exception {
        Path root = repoRoot();
        String baseline = Files.readString(root.resolve(".security/cve-baseline.json"));
        assertThat(baseline)
                .as(".security/cve-baseline.json must report 0 CRITICAL findings after Spring Boot 4.2.1 upgrade")
                .containsPattern("\"CRITICAL\"\\s*:\\s*0");

        assertThat(root.resolve("docs/features/lend/adm/04_loanpayment_poc_dependency_upgrades.feature"))
                .exists();
        assertThat(root.resolve("docs/audit/ELMS-115-FEATURE-ADOPTION.md"))
                .exists();
    }
}
