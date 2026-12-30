package com.alico.loanpaymentservice.governance;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class Elms75Java25BaselineTest {

    private static final List<String> SERVICE_MODULES = List.of(
        "Gateway",
        "Bank-Wide-Services",
        "Loan-Service",
        "Loan-Payment-Service",
        "General-Transaction-Services"
    );

    @Test
    void allModulesAndCiMustTargetJava25LtsNever21Or26() throws IOException {
        Path root = locateRepoRoot();

        for (String module : SERVICE_MODULES) {
            String gradle = Files.readString(root.resolve(module).resolve("build.gradle"));
            assertThat(gradle)
                .as("%s/build.gradle must target Java 25", module)
                .contains("JavaLanguageVersion.of(25)")
                .doesNotContain("JavaLanguageVersion.of(21)")
                .doesNotContain("JavaLanguageVersion.of(26)")
                .doesNotContain("sourceCompatibility = '21'")
                .doesNotContain("sourceCompatibility = '26'");

            String dockerfile = Files.readString(root.resolve(module).resolve("Dockerfile"));
            assertThat(dockerfile)
                .as("%s/Dockerfile must use Java 25 digest-pinned base image", module)
                .contains("eclipse-temurin:25")
                .contains("@sha256:")
                .doesNotContain("java21")
                .doesNotContain(":latest");

            String wrapper = Files.readString(
                root.resolve(module).resolve("gradle/wrapper/gradle-wrapper.properties"));
            assertThat(wrapper)
                .as("%s Gradle wrapper must support Java 25", module)
                .contains("gradle-9.9.4");
        }

        String workflow = Files.readString(root.resolve(".github/workflows/required-gates.yml"));
        assertThat(workflow)
            .contains("java-version: '25'")
            .doesNotContain("java-version: '21'")
            .doesNotContain("java-version: '26'");
    }

    @Test
    void allModulesMustExposeUnfilteredJacocoLineReportsAndBaselineManifest() throws IOException {
        Path root = locateRepoRoot();

        for (String module : SERVICE_MODULES) {
            String gradle = Files.readString(root.resolve(module).resolve("build.gradle"));
            assertThat(gradle)
                .as("%s/build.gradle must apply jacoco without class allow-list exclusions", module)
                .contains("id 'jacoco'")
                .contains("jacocoTestReport")
                .contains("xml.required = true")
                .doesNotContain("includes = [");
        }

        Path manifest = root.resolve("regression/LP-baseline.manifest");
        assertThat(Files.exists(manifest))
            .as("regression/LP-baseline.manifest must exist for ELMS-75")
            .isTrue();

        String content = Files.readString(manifest);
        for (String module : SERVICE_MODULES) {
            assertThat(content).contains(module);
        }
        assertThat(content).contains("LoanUpdateProcessorTest");
        assertThat(content).contains("known-wrong-superseded-by-ELMS-76");
        assertThat(content).contains("Java 25");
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
