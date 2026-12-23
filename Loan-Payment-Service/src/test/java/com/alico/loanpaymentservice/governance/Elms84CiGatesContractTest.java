package com.alico.loanpaymentservice.governance;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class Elms84CiGatesContractTest {

    @Test
    void requiredGatesWorkflowMustEnforceFreeRunnersSecurityCucumberRegressionAndCoverageBadge() throws IOException {
        Path root = locateRepoRoot();
        String workflow = Files.readString(root.resolve(".github/workflows/required-gates.yml"));

        assertThat(workflow)
            .as("Workflow must route runners via vars.CI_RUNNER or copur-free (ADR-021)")
            .contains("vars.CI_RUNNER")
            .contains("copur-free")
            .doesNotContain("macos-")
            .doesNotContain("windows-")
            .doesNotContain("ubuntu-latest-");

        for (String gateName : List.of(
            "ci/security",
            "ci/osv",
            "ci/trivy",
            "ci/build",
            "ci/test",
            "ci/coverage",
            "ci/cucumber",
            "ci/regression"
        )) {
            assertThat(workflow)
                .as("Required gate %s must exist in required-gates.yml", gateName)
                .contains("name: " + gateName);
        }

        assertThat(workflow)
            .contains("osv-scanner")
            .contains("trivy")
            .contains("gitleaks")
            .contains("verify_regression_manifests.py")
            .contains("generate_coverage_badge.py")
            .contains("LoanPaymentCucumberAcceptanceTest");
    }

    @Test
    void executableCucumberAcceptanceSuiteAndCiScriptsMustExistWithoutStubs() throws IOException {
        Path root = locateRepoRoot();

        Path gradle = root.resolve("Loan-Payment-Service/build.gradle");
        String gradleContent = Files.readString(gradle);
        assertThat(gradleContent)
            .contains("io.cucumber:cucumber-java")
            .contains("io.cucumber:cucumber-spring")
            .contains("io.cucumber:cucumber-junit-platform-engine")
            .contains("org.junit.platform:junit-platform-suite");

        Path featureFile = root.resolve("Loan-Payment-Service/src/test/resources/features/loan_payment_acceptance.feature");
        assertThat(Files.exists(featureFile))
            .as("Executable Cucumber feature file must exist")
            .isTrue();
        String featureContent = Files.readString(featureFile);
        assertThat(featureContent)
            .contains("Feature:")
            .contains("Scenario:")
            .contains("Given ")
            .contains("When ")
            .contains("Then ");

        Path stepsFile = root.resolve("Loan-Payment-Service/src/test/java/com/alico/loanpaymentservice/acceptance/LoanPaymentSteps.java");
        assertThat(Files.exists(stepsFile))
            .as("Cucumber step definitions must exist")
            .isTrue();
        assertThat(Files.readString(stepsFile))
            .contains("MockMvc")
            .contains("/api/v1/payment/loan/submit-payment")
            .doesNotContain("PendingException");

        assertThat(Files.exists(root.resolve("scripts/ci/verify_regression_manifests.py"))).isTrue();
        assertThat(Files.exists(root.resolve("scripts/ci/generate_coverage_badge.py"))).isTrue();
        assertThat(Files.exists(root.resolve("scripts/ci/cve_gate.py"))).isTrue();
        assertThat(Files.exists(root.resolve(".security/cve-baseline.json"))).isTrue();
    }

    @Test
    void readmeAndCoverageBadgeMustExistAndShowMeasuredCoverage() throws IOException {
        Path root = locateRepoRoot();

        Path badge = root.resolve(".github/badges/coverage.svg");
        assertThat(Files.exists(badge))
            .as("Generated JaCoCo coverage badge SVG must exist")
            .isTrue();
        String svg = Files.readString(badge);
        assertThat(svg)
            .contains("<svg")
            .contains("coverage")
            .contains("%");

        String readme = Files.readString(root.resolve("ReadMe.md"));
        assertThat(readme)
            .contains(".github/badges/coverage.svg")
            .contains("required-gates.yml");
    }

    private static Path locateRepoRoot() throws IOException {
        for (Path candidate : List.of(Path.of("."), Path.of(".."), Path.of("../.."))) {
            Path resolved = candidate.toAbsolutePath().normalize();
            if (Files.exists(resolved.resolve("ReadMe.md"))) {
                return resolved;
            }
        }
        throw new IOException("Unable to locate repository root from " + Path.of("").toAbsolutePath());
    }
}
