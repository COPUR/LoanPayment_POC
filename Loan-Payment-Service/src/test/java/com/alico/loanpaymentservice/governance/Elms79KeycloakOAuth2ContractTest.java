package com.alico.loanpaymentservice.governance;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class Elms79KeycloakOAuth2ContractTest {

    @Test
    void composeAndRealmAndEnvExampleMustConfigureDigestPinnedKeycloakWithoutCommittedPasswords() throws IOException {
        Path root = locateRepoRoot();

        String compose = Files.readString(root.resolve("docker-compose.yml"));
        assertThat(compose)
                .contains("keycloak:")
                .contains("quay.io/keycloak/keycloak:26.1.0@sha256:")
                .contains("--import-realm")
                .contains("KEYCLOAK_ADMIN_PASSWORD")
                .contains("KEYCLOAK_JWK_SET_URI")
                .contains("KEYCLOAK_ISSUER_URI");

        Path realmPath = root.resolve("deploy/keycloak/realm-loanpayment.json");
        assertThat(realmPath).exists();
        String realmJson = Files.readString(realmPath);
        assertThat(realmJson)
                .contains("\"realm\": \"loanpayment\"")
                .contains("\"CUSTOMER\"")
                .contains("\"LOAN_OFFICER\"")
                .contains("\"ADMIN\"")
                .contains("\"S256\"")
                .contains("demo-customer")
                .contains("demo-officer")
                .contains("demo-admin")
                .doesNotContain("\"credentials\"")
                .doesNotContain("\"value\":");

        Path envExample = root.resolve(".env.example");
        assertThat(envExample).exists();
        String envText = Files.readString(envExample);
        assertThat(envText)
                .contains("KEYCLOAK_ISSUER_URI=")
                .contains("KEYCLOAK_JWK_SET_URI=")
                .contains("KEYCLOAK_ADMIN_PASSWORD=")
                .contains("KEYCLOAK_CLIENT_SECRET=")
                .contains("DEMO_CUSTOMER_PASSWORD=")
                .contains("DEMO_OFFICER_PASSWORD=")
                .contains("DEMO_ADMIN_PASSWORD=");
    }

    @Test
    void allServicesMustValidateOAuth2JwksAndRetireBankWideTokenIssuance() throws IOException {
        Path root = locateRepoRoot();

        for (String module : List.of(
                "Gateway",
                "Bank-Wide-Services",
                "Loan-Service",
                "Loan-Payment-Service",
                "General-Transaction-Services")) {
            String gradle = Files.readString(root.resolve(module).resolve("build.gradle"));
            assertThat(gradle)
                    .as("%s/build.gradle must include spring-boot-starter-oauth2-resource-server", module)
                    .contains("spring-boot-starter-oauth2-resource-server");

            String appYml = Files.readString(root.resolve(module).resolve("src/main/resources/application.yml"));
            assertThat(appYml)
                    .as("%s/application.yml must bind jwk-set-uri via KEYCLOAK_JWK_SET_URI", module)
                    .contains("KEYCLOAK_JWK_SET_URI");
        }

        String loanPaySec = Files.readString(root.resolve(
                "Loan-Payment-Service/src/main/java/com/alico/loanpaymentservice/security/SecurityConfig.java"));
        assertThat(loanPaySec)
                .doesNotContain("ORANGES_ARE_STRONG_TEST_SECRET_KEY_256")
                .contains("withJwkSetUri");

        String loanSec = Files.readString(root.resolve(
                "Loan-Service/src/main/java/com/alico/loanservice/config/SecurityConfig.java"));
        assertThat(loanSec)
                .doesNotContain("\"/loan/**\", \"/api/v1/loan/**\", \"/actuator/**\", \"/v3/api-docs/**\").permitAll()")
                .contains("oauth2ResourceServer")
                .contains("ADMIN")
                .contains("LOAN_OFFICER")
                .contains("CUSTOMER");

        String loanYml = Files.readString(root.resolve("Loan-Service/src/main/resources/application.yml"));
        assertThat(loanYml).doesNotContain("admin-password");

        String bankWideAuth = Files.readString(root.resolve(
                "Bank-Wide-Services/src/main/java/com/alico/bankwideservices/controller/AuthController.java"));
        assertThat(bankWideAuth)
                .contains("HttpStatus.GONE")
                .contains("token_issuance_retired")
                .doesNotContain("authService.authenticate");

        String bankWideYml = Files.readString(root.resolve("Bank-Wide-Services/src/main/resources/application.yml"));
        assertThat(bankWideYml)
                .doesNotContain("YourSecretKeyForSigningJWTTokensShouldBeLongEnough");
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
