package com.alico.loanpaymentservice.governance;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class Elms77BianBoundariesContractTest {

    @Test
    void currentAccountAndPaymentExecutionServicesMustExistWithDedicatedSchemasJava25AndNoXa() throws IOException {
        Path root = locateRepoRoot();

        for (String svc : List.of("Current-Account-Service", "Payment-Execution-Service")) {
            Path dir = root.resolve(svc);
            assertThat(dir.resolve("build.gradle")).exists();
            assertThat(dir.resolve("gradlew")).exists();
            String gradle = Files.readString(dir.resolve("build.gradle"));
            assertThat(gradle)
                    .contains("JavaLanguageVersion.of(25)")
                    .contains("org.postgresql:postgresql")
                    .contains("org.flywaydb:flyway-core")
                    .contains("minimum = 0.85")
                    .doesNotContain("com.h2database:h2")
                    .doesNotContain("atomikos")
                    .doesNotContain("narayana");
        }

        String caSql = Files.readString(root.resolve("Current-Account-Service/src/main/resources/db/migration/V1__init.sql"));
        assertThat(caSql)
                .contains("current_account")
                .contains("UNIQUE")
                .contains("rejected_debit_audits")
                .contains("outbox_events");

        String peSql = Files.readString(root.resolve("Payment-Execution-Service/src/main/resources/db/migration/V1__init.sql"));
        assertThat(peSql)
                .contains("payment_execution")
                .contains("payment_control_records")
                .contains("outbox_events");

        String compose = Files.readString(root.resolve("docker-compose.yml"));
        assertThat(compose)
                .contains("current-account-service:")
                .contains("payment-execution-service:")
                .contains("LP_OUTBOX_MODE");
    }

    @Test
    void existingLoanAndPaymentServicesMustFollowSpringTransactionAndOutboxRules() throws IOException {
        Path root = locateRepoRoot();

        String loanService = Files.readString(root.resolve(
                "Loan-Service/src/main/java/com/alico/loanservice/service/LoanService.java"));
        assertThat(loanService)
                .contains("org.springframework.transaction.annotation.Transactional")
                .doesNotContain("jakarta.transaction.Transactional")
                .contains("readOnly = true")
                .doesNotContain("kafkaTemplate.send");

        String loanPayService = Files.readString(root.resolve(
                "Loan-Payment-Service/src/main/java/com/alico/loanpaymentservice/service/LoanPaymentService.java"));
        assertThat(loanPayService)
                .contains("org.springframework.transaction.annotation.Transactional")
                .doesNotContain("jakarta.transaction.Transactional")
                .contains("readOnly = true");

        String loanOutbox = Files.readString(root.resolve(
                "Loan-Service/src/main/java/com/alico/loanservice/outbox/OutboxPublisher.java"));
        assertThat(loanOutbox)
                .contains("lp.outbox.mode")
                .doesNotContain(".whenComplete(");

        String payOutbox = Files.readString(root.resolve(
                "Loan-Payment-Service/src/main/java/com/alico/loanpaymentservice/outbox/OutboxPublisher.java"));
        assertThat(payOutbox)
                .contains("lp.outbox.mode")
                .doesNotContain(".whenComplete(");
    }

    private static Path locateRepoRoot() {
        Path cur = Path.of("").toAbsolutePath();
        while (cur != null && !Files.exists(cur.resolve("docker-compose.yml"))) {
            cur = cur.getParent();
        }
        assertThat(cur).as("Repository root with docker-compose.yml must exist").isNotNull();
        return cur;
    }
}
