package com.alico.loanpaymentservice.governance;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Locked governance test for ELMS-109 (Fix Area A: RULE-DB-09 outbox relays & RULE-DB-13 open-in-view).
 * Committed read-only (chmod 444) before any fix; never edited afterwards.
 */
class Elms109FixAreaALockedTest {

    private static final List<String> OUTBOX_RELAYS = List.of(
            "Current-Account-Service/src/main/java/com/alico/currentaccount/outbox/CurrentAccountOutboxRelay.java",
            "Payment-Execution-Service/src/main/java/com/alico/paymentexecution/outbox/PaymentExecutionOutboxRelay.java",
            "Loan-Payment-Service/src/main/java/com/alico/loanpaymentservice/outbox/OutboxPublisher.java",
            "Loan-Service/src/main/java/com/alico/loanservice/outbox/OutboxPublisher.java"
    );

    private static final List<String> OUTBOX_REPOS = List.of(
            "Current-Account-Service/src/main/java/com/alico/currentaccount/repository/OutboxEventRepository.java",
            "Payment-Execution-Service/src/main/java/com/alico/paymentexecution/repository/OutboxEventRepository.java",
            "Loan-Payment-Service/src/main/java/com/alico/loanpaymentservice/outbox/repo/OutboxEventRepository.java",
            "Loan-Service/src/main/java/com/alico/loanservice/outbox/repo/OutboxEventRepository.java"
    );

    private static final List<String> JPA_APPLICATION_YMLS = List.of(
            "Bank-Wide-Services/src/main/resources/application.yml",
            "Current-Account-Service/src/main/resources/application.yml",
            "General-Transaction-Services/src/main/resources/application.yml",
            "Loan-Payment-Service/src/main/resources/application.yml",
            "Loan-Service/src/main/resources/application.yml",
            "Payment-Execution-Service/src/main/resources/application.yml"
    );

    private static final Pattern TRANSACTIONAL_ON_PUBLISH =
            Pattern.compile("@Transactional[^;{}]*publishOutboxEvents", Pattern.DOTALL);

    private static Path repoRoot() {
        Path cwd = Path.of("").toAbsolutePath();
        if (Files.exists(cwd.resolve("Bank-Wide-Services"))) {
            return cwd;
        }
        return cwd.getParent();
    }

    @Test
    void outboxRelaysMustNotHoldTransactionalAcrossKafkaIoAndMustKeepSkipLocked() throws Exception {
        Path root = repoRoot();
        for (String rel : OUTBOX_RELAYS) {
            String src = Files.readString(root.resolve(rel));
            assertThat(TRANSACTIONAL_ON_PUBLISH.matcher(src).find())
                    .as("[BLOCKER][RULE-DB-09] %s must not annotate publishOutboxEvents with @Transactional", rel)
                    .isFalse();
        }
        for (String rel : OUTBOX_REPOS) {
            String src = Files.readString(root.resolve(rel));
            assertThat(src)
                    .as("%s must preserve FOR UPDATE SKIP LOCKED", rel)
                    .contains("FOR UPDATE SKIP LOCKED");
        }
    }

    @Test
    void allSixJpaServicesMustDisableOpenInView() throws Exception {
        Path root = repoRoot();
        for (String rel : JPA_APPLICATION_YMLS) {
            String yml = Files.readString(root.resolve(rel));
            assertThat(yml)
                    .as("[CRITICAL][RULE-DB-13] %s must explicitly set open-in-view: false", rel)
                    .containsPattern("open-in-view:\\s*false");
        }
    }

    @Test
    void gherkinFeatureExists() {
        assertThat(repoRoot().resolve("docs/features/lend/adm/09_loanpayment_poc_gp_fix_a_http_resilience.feature"))
                .exists();
    }
}
