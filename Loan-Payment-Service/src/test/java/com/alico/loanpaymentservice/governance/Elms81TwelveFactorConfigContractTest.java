package com.alico.loanpaymentservice.governance;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.FileSystemResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Elms81TwelveFactorConfigContractTest {

    private static final List<String> ALL_MODULES = List.of(
            "Gateway",
            "Bank-Wide-Services",
            "Loan-Service",
            "Loan-Payment-Service",
            "General-Transaction-Services",
            "Current-Account-Service",
            "Payment-Execution-Service"
    );

    private static final List<String> JPA_MODULES = List.of(
            "Bank-Wide-Services",
            "Loan-Service",
            "Loan-Payment-Service",
            "General-Transaction-Services",
            "Current-Account-Service",
            "Payment-Execution-Service"
    );

    private static final Pattern ENV_ENTRY = Pattern.compile("^([A-Z0-9_]+)=(.*)$", Pattern.MULTILINE);

    @Test
    void envExampleTracksAllBackingServicesAndLeavesAllSecretsBlank() throws IOException {
        Path root = locateRepoRoot();
        String envExample = Files.readString(root.resolve(".env.example"));

        for (String expectedKey : List.of(
                "POSTGRES_DB",
                "POSTGRES_USER",
                "POSTGRES_PASSWORD",
                "DB_URL",
                "DB_USERNAME",
                "DB_PASSWORD",
                "SPRING_KAFKA_BOOTSTRAP_SERVERS",
                "KAFKA_BOOTSTRAP_SERVERS",
                "KAFKA_SERVERS",
                "REDIS_HOST",
                "REDIS_PORT",
                "REDIS_PASSWORD",
                "KEYCLOAK_ADMIN",
                "KEYCLOAK_ADMIN_PASSWORD",
                "KEYCLOAK_CLIENT_SECRET",
                "KEYCLOAK_ISSUER_URI",
                "KEYCLOAK_JWK_SET_URI",
                "JWT_SECRET",
                "OIDC_TOKEN_SIGNING_KEY",
                "PUBLIC_BASE_URL",
                "ALLOWED_ORIGINS",
                "BANKWIDE_SERVICE_URL",
                "LOAN_SERVICE_URL",
                "PAYMENT_SERVICE_URL",
                "CURRENT_ACCOUNT_SERVICE_URL",
                "PAYMENT_EXECUTION_SERVICE_URL",
                "ZIPKIN_URL",
                "LP_OUTBOX_MODE"
        )) {
            assertThat(envExample)
                    .as(".env.example must document %s", expectedKey)
                    .contains(expectedKey + "=");
        }

        Matcher matcher = ENV_ENTRY.matcher(envExample);
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = matcher.group(2).trim();
            if (key.contains("PASSWORD") || key.contains("SECRET") || key.contains("SIGNING_KEY")) {
                assertThat(value)
                        .as("Secret key %s in .env.example must remain empty", key)
                        .isEmpty();
            }
        }
    }

    @Test
    void mainConfigsAndJavaSourcesHaveZeroHardcodedSecretsUrlsOrHostsOutsideEnvPlaceholders() throws IOException {
        Path root = locateRepoRoot();

        for (String module : JPA_MODULES) {
            Path appYmlPath = root.resolve(module).resolve("src/main/resources/application.yml");
            String yml = Files.readString(appYmlPath);
            assertThat(yml)
                    .as("%s application.yml must bind password strictly from DB_PASSWORD without fallback", module)
                    .contains("${DB_PASSWORD}")
                    .doesNotContain("${DB_PASSWORD:")
                    .doesNotContain("mongodb://")
                    .doesNotContain("localhost:9092")
                    .doesNotContain("localhost:5432")
                    .doesNotContain("http://localhost:")
                    .doesNotContain("http://zipkin:");
            assertThat(yml)
                    .as("%s application.yml must attach Kafka via env", module)
                    .contains("BOOTSTRAP_SERVERS");
        }

        String gatewayYml = Files.readString(root.resolve("Gateway/src/main/resources/application.yml"));
        assertThat(gatewayYml)
                .as("Gateway application.yml must bind secrets and backing services cleanly via env")
                .contains("${JWT_SECRET}")
                .doesNotContain("dev-only-unused-placeholder")
                .doesNotContain("${JWT_SECRET:")
                .doesNotContain("localhost:6379")
                .doesNotContain("localhost:9092")
                .doesNotContain("http://localhost:")
                .doesNotContain("http://bankwide-services:")
                .doesNotContain("http://loan-service:")
                .doesNotContain("http://loan-payment-service:")
                .doesNotContain("http://zipkin:");

        for (String module : ALL_MODULES) {
            Path javaMain = root.resolve(module).resolve("src/main/java");
            try (Stream<Path> walk = Files.walk(javaMain)) {
                for (Path file : walk.filter(p -> p.toString().endsWith(".java")).toList()) {
                    String src = Files.readString(file);
                    String rel = root.relativize(file).toString();
                    for (String line : src.lines().toList()) {
                        if (line.contains("@Value(")) {
                            assertThat(line)
                                    .as("%s @Value must not bake localhost, literal ports, or service URLs", rel)
                                    .doesNotContain("localhost")
                                    .doesNotContain("127.0.0.1")
                                    .doesNotContain("http://")
                                    .doesNotContain("https://")
                                    .doesNotContain(":6379")
                                    .doesNotContain(":9092");
                        }
                    }
                }
            }
        }
    }

    @Test
    void dockerComposeFailsFastOnMissingRequiredSecretsAndAttachesBackingServicesViaEnv() throws IOException {
        Path root = locateRepoRoot();
        String compose = Files.readString(root.resolve("docker-compose.yml"));
        assertThat(compose)
                .doesNotContain("${POSTGRES_PASSWORD:-loanpayment}")
                .doesNotContain("${POSTGRES_PASSWORD:loanpayment}")
                .contains("${POSTGRES_PASSWORD:?Set POSTGRES_PASSWORD in .env}")
                .contains("${KEYCLOAK_ADMIN_PASSWORD:?Set KEYCLOAK_ADMIN_PASSWORD in .env}")
                .contains("${JWT_SECRET:?Set JWT_SECRET in .env}")
                .contains("REDIS_HOST:")
                .contains("SPRING_KAFKA_BOOTSTRAP_SERVERS:")
                .contains("KEYCLOAK_JWK_SET_URI:");
    }

    @Test
    void servicesFailFastWhenRequiredSecretEnvVarsAreMissing() {
        Path root = locateRepoRoot();
        for (String module : JPA_MODULES) {
            YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
            yaml.setResources(new FileSystemResource(root.resolve(module).resolve("src/main/resources/application.yml")));
            Properties props = yaml.getObject();
            assertThat(props).isNotNull();

            MutablePropertySources sources = new MutablePropertySources();
            sources.addLast(new PropertiesPropertySource("yaml", props));
            PropertySourcesPropertyResolver strictResolver = new PropertySourcesPropertyResolver(sources);
            strictResolver.setIgnoreUnresolvableNestedPlaceholders(false);

            assertThatThrownBy(() -> strictResolver.getRequiredProperty("spring.datasource.password"))
                    .as("%s must fail fast when DB_PASSWORD is unset", module)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("DB_PASSWORD");

            sources.addFirst(new MapPropertySource("env", Map.of(
                    "DB_URL", "jdbc:postgresql://db-host:5432/loanpayment",
                    "DB_USERNAME", "svc_user",
                    "DB_PASSWORD", "ephemeral-ci-db-secret"
            )));
            assertThat(strictResolver.getRequiredProperty("spring.datasource.url"))
                    .isEqualTo("jdbc:postgresql://db-host:5432/loanpayment");
            assertThat(strictResolver.getRequiredProperty("spring.datasource.password"))
                    .isEqualTo("ephemeral-ci-db-secret");
        }
    }

    private static Path locateRepoRoot() {
        for (Path candidate : List.of(Path.of("."), Path.of(".."), Path.of("../.."))) {
            Path resolved = candidate.toAbsolutePath().normalize();
            if (Files.exists(resolved.resolve("ReadMe.md"))) {
                return resolved;
            }
        }
        throw new IllegalStateException("Repository root not found");
    }
}
