package com.alico.loanpaymentservice;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Locked acceptance test for LoanPayment_POC Golden Principles Additions
 * (RULE-DB-14 applicability, RULE-DB-07 addendum, RULE-SEC-10, RULE-SEC-11, RULE-DB-05, RULE-K8S-01).
 */
class GoldenPrinciplesAdditionsLockedTest {

    private static final List<String> JPA_SERVICES = List.of(
            "Bank-Wide-Services",
            "Current-Account-Service",
            "General-Transaction-Services",
            "Loan-Payment-Service",
            "Loan-Service",
            "Payment-Execution-Service");

    private static final List<String> DOCKERFILE_SERVICES = List.of(
            "Bank-Wide-Services",
            "Gateway",
            "General-Transaction-Services",
            "Loan-Payment-Service",
            "Loan-Service");

    private static final Pattern SESSION_STATE_BAN = Pattern.compile(
            "(?i)\\b(SET\\s+LOCAL\\s+app\\.|LISTEN\\s+[a-z_]|NOTIFY\\s+[a-z_]|pg_advisory_lock\\s*\\()");

    @Test
    void ruleDb14AndSec11ApplicabilityAdrAndRoleSeparationAreRecorded() throws IOException {
        Path root = resolveRepoRoot();
        String adrs = concatMatching(root.resolve("docs/adr"), ".md");
        assertThat(adrs)
                .as("RULE-DB-14/SEC-11: applicability ADR under docs/adr/ must document single-tenant scope")
                .contains("RULE-DB-14")
                .contains("RULE-SEC-11");
        assertThat(adrs.toUpperCase(Locale.ROOT))
                .contains("FORCE ROW LEVEL SECURITY")
                .contains("NOSUPERUSER")
                .contains("NOBYPASSRLS");
    }

    @Test
    void ruleDb07AddendumPoolingAndTlsVerifyFullAreConfiguredAcrossServices() throws IOException {
        Path root = resolveRepoRoot();
        String compose = Files.readString(root.resolve("docker-compose.yml"), StandardCharsets.UTF_8);
        String deploy = concatMatching(root.resolve("deploy"), ".ini")
                + "\n" + concatMatching(root.resolve("deploy"), ".yml")
                + "\n" + concatMatching(root.resolve("deploy"), ".yaml");
        String infra = compose + "\n" + deploy;

        assertThat(infra)
                .as("RULE-DB-07 addendum: PgBouncer pool_mode = transaction must be configured")
                .contains("pool_mode");

        for (String svc : JPA_SERVICES) {
            Path appYml = root.resolve(svc).resolve("src/main/resources/application.yml");
            String yml = Files.readString(appYml, StandardCharsets.UTF_8);
            assertThat(yml)
                    .as("RULE-DB-07 addendum: %s must enforce sslmode=verify-full", svc)
                    .contains("verify-full");
            boolean preparedCompat = yml.contains("prepareThreshold=0")
                    || infra.contains("max_prepared_statements");
            assertThat(preparedCompat)
                    .as("RULE-DB-07 addendum: %s must set prepareThreshold=0 or max_prepared_statements", svc)
                    .isTrue();
            String javaSrc = concatMatching(root.resolve(svc).resolve("src/main/java"), ".java");
            assertThat(SESSION_STATE_BAN.matcher(javaSrc).find())
                    .as("RULE-DB-07 addendum: %s must not use session SET/LISTEN/NOTIFY/advisory lock", svc)
                    .isFalse();
        }
    }

    @Test
    void ruleSec10ComplianceAuditTrailIsEnabled() throws IOException {
        Path root = resolveRepoRoot();
        StringBuilder combined = new StringBuilder();
        for (String svc : JPA_SERVICES) {
            combined.append(concatMatching(root.resolve(svc).resolve("src/main/resources/db/migration"), ".sql"));
            combined.append(concatMatching(root.resolve(svc).resolve("src/main/java"), ".java"));
        }
        String lower = combined.toString().toLowerCase(Locale.ROOT);
        boolean auditConfigured = lower.contains("pgaudit")
                || (lower.contains("compliance_audit") && combined.toString().contains("REQUIRES_NEW"));
        assertThat(auditConfigured)
                .as("RULE-SEC-10: PostgreSQL pgAudit extension or REQUIRES_NEW compliance audit hook required")
                .isTrue();
    }

    @Test
    void existingV4BlockersOpenInViewAndNonRootDockerfilesAreClosed() throws IOException {
        Path root = resolveRepoRoot();
        for (String svc : JPA_SERVICES) {
            Path appYml = root.resolve(svc).resolve("src/main/resources/application.yml");
            String yml = Files.readString(appYml, StandardCharsets.UTF_8);
            assertThat(yml)
                    .as("RULE-DB-05: %s must explicitly set open-in-view: false", svc)
                    .contains("open-in-view: false");
        }
        for (String svc : DOCKERFILE_SERVICES) {
            Path dockerfile = root.resolve(svc).resolve("Dockerfile");
            String content = Files.readString(dockerfile, StandardCharsets.UTF_8);
            assertThat(content)
                    .as("RULE-K8S-01: %s/Dockerfile must specify a non-root USER", svc)
                    .containsPattern("(?m)^USER\\s+\\S+");
        }
    }

    private static Path resolveRepoRoot() {
        Path cwd = Path.of("").toAbsolutePath();
        if (Files.isRegularFile(cwd.resolve("docker-compose.yml"))) {
            return cwd;
        }
        Path parent = cwd.getParent();
        if (parent != null && Files.isRegularFile(parent.resolve("docker-compose.yml"))) {
            return parent;
        }
        return cwd;
    }

    private static String concatMatching(Path dir, String suffix) throws IOException {
        if (!Files.isDirectory(dir)) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try (Stream<Path> walk = Files.walk(dir)) {
            List<Path> paths = walk.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(suffix))
                    .sorted()
                    .toList();
            for (Path p : paths) {
                sb.append(Files.readString(p, StandardCharsets.UTF_8)).append('\n');
            }
        }
        return sb.toString();
    }
}
