package com.alico.loanpaymentservice.governance;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class Elms80SecurityHardeningContractTest {

    private static final List<String> ALL_SERVICE_MODULES = List.of(
        "Gateway",
        "Bank-Wide-Services",
        "Loan-Service",
        "Loan-Payment-Service",
        "General-Transaction-Services",
        "Current-Account-Service",
        "Payment-Execution-Service"
    );

    @Test
    void allSevenServicesMustEnforceOAuth2JwksDenyByDefaultAndNoLegacyJwtLib() throws IOException {
        Path root = locateRepoRoot();

        for (String module : ALL_SERVICE_MODULES) {
            String gradle = Files.readString(root.resolve(module).resolve("build.gradle"));
            assertThat(gradle)
                .as("%s/build.gradle must include OAuth2 resource server and zero H2 / legacy spring-security-jwt", module)
                .contains("spring-boot-starter-oauth2-resource-server")
                .doesNotContain("com.h2database:h2")
                .doesNotContain("spring-security-jwt:1.1.1.RELEASE");

            String appYml = Files.readString(root.resolve(module).resolve("src/main/resources/application.yml"));
            assertThat(appYml)
                .as("%s/application.yml must configure KEYCLOAK_JWK_SET_URI and zero H2 console", module)
                .contains("KEYCLOAK_JWK_SET_URI")
                .doesNotContain("h2-console");
        }

        String currentAccountSec = Files.readString(root.resolve(
            "Current-Account-Service/src/main/java/com/alico/currentaccount/config/SecurityConfig.java"));
        assertThat(currentAccountSec)
            .contains("oauth2ResourceServer")
            .contains("withJwkSetUri")
            .contains("anyRequest().authenticated()");

        String paymentExecSec = Files.readString(root.resolve(
            "Payment-Execution-Service/src/main/java/com/alico/paymentexecution/config/SecurityConfig.java"));
        assertThat(paymentExecSec)
            .contains("oauth2ResourceServer")
            .contains("withJwkSetUri")
            .contains("anyRequest().authenticated()");

        String gatewaySec = Files.readString(root.resolve(
            "Gateway/src/main/java/com/alico/gateway/auth/config/GatewaySecurityConfig.java"));
        assertThat(gatewaySec)
            .contains("/api/v1/accounts/**")
            .contains("/api/v1/payment-executions/**")
            .contains("anyExchange().authenticated()");
    }

    @Test
    void cryptoInventoryDockerfilesComposeAndCiMustMeetAdr018Adr020AndSupplyChainRules() throws IOException {
        Path root = locateRepoRoot();

        Path inventory = root.resolve(".security/crypto-inventory.yaml");
        assertThat(inventory)
            .as(".security/crypto-inventory.yaml must exist per ADR-020")
            .exists();
        String yaml = Files.readString(inventory);
        assertThat(yaml)
            .contains("schema: crypto-inventory/v1")
            .contains("repo: COPUR/LoanPayment_POC")
            .contains("kaneo_project: ELMS")
            .contains("tls_termination: gateway")
            .contains("gateway-ingress")
            .contains("keycloak-idp")
            .contains("current-account-service")
            .contains("payment-execution-service");

        for (String dockerMod : List.of(
            "Gateway",
            "Bank-Wide-Services",
            "Loan-Service",
            "Loan-Payment-Service",
            "General-Transaction-Services"
        )) {
            String dockerfile = Files.readString(root.resolve(dockerMod).resolve("Dockerfile"));
            assertThat(dockerfile)
                .as("%s/Dockerfile must pin base image by digest and run as non-root USER (DS-0002)", dockerMod)
                .contains("@sha256:")
                .contains("USER ")
                .doesNotContain(":latest");
        }

        String compose = Files.readString(root.resolve("docker-compose.yml"));
        assertThat(compose)
            .contains("keycloak:")
            .contains("quay.io/keycloak/keycloak:26.1.0@sha256:");
        // Ensure current-account-service & payment-execution-service also wire KEYCLOAK_JWK_SET_URI
        int caIdx = compose.indexOf("\n  current-account-service:");
        int peIdx = compose.indexOf("\n  payment-execution-service:");
        assertThat(caIdx).isPositive();
        assertThat(peIdx).isGreaterThan(caIdx);
        assertThat(compose.substring(caIdx, peIdx)).contains("KEYCLOAK_JWK_SET_URI");
        assertThat(compose.substring(peIdx)).contains("KEYCLOAK_JWK_SET_URI");

        String workflow = Files.readString(root.resolve(".github/workflows/required-gates.yml"));
        assertThat(workflow)
            .contains("name: ci/security")
            .contains("name: ci/osv")
            .contains("name: ci/trivy");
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
