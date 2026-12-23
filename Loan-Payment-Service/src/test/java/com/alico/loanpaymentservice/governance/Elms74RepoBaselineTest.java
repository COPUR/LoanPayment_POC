package com.alico.loanpaymentservice.governance;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class Elms74RepoBaselineTest {

    @Test
    void evaluationLicenseMustExistAndRestrictToEvaluationOnlyAllRightsReserved() throws IOException {
        Path root = locateRepoRoot();
        Path licenseFile = root.resolve("LICENSE");
        assertThat(Files.exists(licenseFile))
            .as("Root LICENSE must exist per ADR-029 Decision 8")
            .isTrue();

        String content = Files.readString(licenseFile);
        assertThat(content).contains("Evaluation");
        assertThat(content.toLowerCase()).contains("evaluation only");
        assertThat(content).contains("All Rights Reserved");
        assertThat(content).doesNotContain("MIT License");
        assertThat(content).doesNotContain("Apache License");
    }

    @Test
    void hygieneBaselineMustRecordScanPr4AssessmentAndDeferredElms93Removals() throws IOException {
        Path root = locateRepoRoot();
        Path baselineDoc = root.resolve("docs/HYGIENE_BASELINE.md");
        assertThat(Files.exists(baselineDoc))
            .as("docs/HYGIENE_BASELINE.md must exist for ELMS-74")
            .isTrue();

        String doc = Files.readString(baselineDoc);
        assertThat(doc).contains("COPUR/LoanPayment_POC");
        assertThat(doc).contains("ADR-029 Amendment 1");
        assertThat(doc).contains("PR #4");
        assertThat(doc).contains("ELMS-93");
        assertThat(doc).contains("logs/*.log");
        assertThat(doc).contains("Orange_POC.iml");
        assertThat(doc).contains("orange-umbrealla/");
        assertThat(doc).contains("inFlightMongoDBConnectivityActionPlan.md");
        assertThat(doc).contains("deploy-helm.sh");
        assertThat(doc).contains("ELMS-80");
        assertThat(doc).contains("ELMS-81");
    }

    private static Path locateRepoRoot() throws IOException {
        for (Path candidate : List.of(Path.of("."), Path.of(".."), Path.of("../.."))) {
            Path resolved = candidate.toAbsolutePath().normalize();
            if (Files.exists(resolved.resolve(".gitleaks.toml"))
                    || Files.exists(resolved.resolve("ReadMe.md"))) {
                return resolved;
            }
        }
        throw new IOException("Unable to locate repository root from " + Path.of("").toAbsolutePath());
    }
}
