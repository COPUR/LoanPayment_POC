package com.alico.loanpaymentservice.governance;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Locked governance test for ELMS-114 (Fix Area F: GP-12 non-root Java 25 Dockerfiles, GP-18 root hygiene, PR #13 rebase plan).
 * Committed read-only (chmod 444) before any fix; never edited afterwards.
 */
class Elms114FixAreaFLockedTest {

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
    void allSevenModulesHaveDigestPinnedJava25NonRootDockerfiles() throws Exception {
        Path root = repoRoot();
        for (String mod : MODULES) {
            Path df = root.resolve(mod + "/Dockerfile");
            assertThat(df)
                    .as("[CRITICAL][GP-12] %s/Dockerfile must exist", mod)
                    .exists();
            String content = Files.readString(df);
            assertThat(content)
                    .as("[CRITICAL][GP-12] %s/Dockerfile must pin Java 25 LTS digest base image", mod)
                    .contains("eclipse-temurin:25.0.5.1_2-jre-alpine-3.24@sha256:");
            assertThat(content)
                    .as("[CRITICAL][GP-12] %s/Dockerfile must run as non-root USER", mod)
                    .containsPattern("(?m)^USER\\s+(?!root\\b)\\S+");
        }
    }

    @Test
    void staleRootArtifactsAreRemovedAndPr13RebasePlanExists() {
        Path root = repoRoot();
        assertThat(root.resolve("Orange_POC.iml")).doesNotExist();
        assertThat(root.resolve(".gitpod.yml")).doesNotExist();
        assertThat(root.resolve("inFlightMongoDBConnectivityActionPlan.md")).doesNotExist();
        assertThat(root.resolve("docs/features/lend/adm/14_loanpayment_poc_gp_fix_f_pr13_conflicts.feature")).exists();
        assertThat(root.resolve("docs/audit/ELMS-114-PR13-REBASE-PLAN.md")).exists();
    }
}
