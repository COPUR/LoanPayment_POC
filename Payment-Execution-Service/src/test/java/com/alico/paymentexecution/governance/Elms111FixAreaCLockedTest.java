package com.alico.paymentexecution.governance;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Locked governance test for ELMS-111 (Fix Area C: GP-22 explicit HTTP connect/read timeouts).
 * Committed read-only (chmod 444) before any fix; never edited afterwards.
 */
class Elms111FixAreaCLockedTest {

    private static Path repoRoot() {
        Path cwd = Path.of("").toAbsolutePath();
        if (Files.exists(cwd.resolve("Payment-Execution-Service"))) {
            return cwd;
        }
        return cwd.getParent();
    }

    @Test
    void restDomainPortsMustConfigureExplicitConnectAndReadTimeouts() throws Exception {
        String src = Files.readString(repoRoot().resolve(
                "Payment-Execution-Service/src/main/java/com/alico/paymentexecution/port/RestDomainPorts.java"));
        assertThat(src)
                .as("[CRITICAL][GP-22] RestDomainPorts must configure a requestFactory with explicit timeouts")
                .contains("requestFactory")
                .contains("setConnectTimeout")
                .contains("setReadTimeout");
    }

    @Test
    void gatewayWebClientsMustConfigureExplicitConnectAndResponseTimeouts() throws Exception {
        String jwtClient = Files.readString(repoRoot().resolve(
                "Gateway/src/main/java/com/alico/gateway/auth/client/JWTAuthServiceClient.java"));
        assertThat(jwtClient)
                .as("[CRITICAL][GP-22] JWTAuthServiceClient must configure Reactor Netty connect & responseTimeout")
                .contains("CONNECT_TIMEOUT_MILLIS")
                .contains("responseTimeout");

        String webClientConfig = Files.readString(repoRoot().resolve(
                "Gateway/src/main/java/com/alico/gateway/auth/client/WebClientConfig.java"));
        assertThat(webClientConfig)
                .as("[CRITICAL][GP-22] WebClientConfig must configure Reactor Netty connect & responseTimeout")
                .contains("CONNECT_TIMEOUT_MILLIS")
                .contains("responseTimeout");
    }

    @Test
    void gherkinFeatureExists() {
        assertThat(repoRoot().resolve("docs/features/lend/adm/11_loanpayment_poc_gp_fix_c_gateway_auth.feature"))
                .exists();
    }
}
