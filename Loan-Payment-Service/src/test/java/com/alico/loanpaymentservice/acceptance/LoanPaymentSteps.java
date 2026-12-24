package com.alico.loanpaymentservice.acceptance;

import com.alico.loanpaymentservice.dto.LoanPaymentArrangementCreateRequestDto;
import com.alico.loanpaymentservice.dto.SubmitPaymentRequestDto;
import com.alico.loanpaymentservice.entity.LoanPaymentArrangement;
import com.alico.loanpaymentservice.outbox.repo.OutboxEventRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentArrangementRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentTxRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.cucumber.java.Before;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

public class LoanPaymentSteps {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private LoanPaymentArrangementRepository arrangementRepo;

    @Autowired
    private LoanPaymentTxRepository txRepo;

    @Autowired
    private OutboxEventRepository outboxRepo;

    private boolean authenticated;
    private int lastStatus;
    private JsonNode lastJson;
    private String firstTransactionId;
    private LocalDateTime baselineDueDate;

    @Before
    public void cleanDatabase() {
        outboxRepo.deleteAll();
        txRepo.deleteAll();
        arrangementRepo.deleteAll();
        authenticated = false;
        lastStatus = 0;
        lastJson = null;
        firstTransactionId = null;
        baselineDueDate = LocalDateTime.now().plusDays(10);
    }

    @Given("an authenticated customer token for arrangement flow")
    public void authenticatedCustomerToken() {
        this.authenticated = true;
    }

    @Given("an unauthenticated client")
    public void unauthenticatedClient() {
        this.authenticated = false;
    }

    @And("an existing arrangement {string} for loan {string} with totalAmount {bigdecimal} due in {int} days")
    public void existingArrangement(String arrangementUuid, String loanUuid, BigDecimal totalAmount, int days) {
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementUUID(arrangementUuid);
        arrangement.setLoanAgreementUUID(loanUuid);
        arrangement.setTotalAmount(totalAmount);
        arrangement.setInstallmentSize(4);
        arrangement.setExpectedPaymentDate(baselineDueDate.withNano(0));
        arrangementRepo.save(arrangement);
    }

    @When("the client creates a loan payment arrangement {string} for loan {string} with totalAmount {bigdecimal} in {int} installments due in {int} days")
    public void createArrangement(String arrangementUuid, String loanUuid, BigDecimal totalAmount, int installments, int days) throws Exception {
        LoanPaymentArrangementCreateRequestDto dto = new LoanPaymentArrangementCreateRequestDto();
        dto.setArrangementUUID(arrangementUuid);
        dto.setLoanAgreementUUID(loanUuid);
        dto.setTotalAmount(totalAmount);
        dto.setInstallmentSize(installments);
        dto.setExpectedPaymentDate(baselineDueDate.withNano(0));

        executePost("/api/v1/payment/loan/arrangement", dto, null);
    }

    @When("the client submits a payment of {bigdecimal} on arrangement {string} with idempotency key {string}")
    public void submitPayment(BigDecimal payAmount, String arrangementUuid, String idempotencyKey) throws Exception {
        SubmitPaymentRequestDto dto = new SubmitPaymentRequestDto();
        dto.setArrangementUUID(arrangementUuid);
        dto.setPayAmount(payAmount);
        dto.setPaymentDate(baselineDueDate.minusDays(5).withNano(0));
        dto.setIdempotencyKey(idempotencyKey);

        executePost("/api/v1/payment/loan/submit-payment", dto, idempotencyKey);
        if (lastStatus == 200 && lastJson != null && lastJson.hasNonNull("transactionId") && firstTransactionId == null) {
            firstTransactionId = lastJson.get("transactionId").asText();
        }
    }

    @When("the client replays the same payment of {bigdecimal} on arrangement {string} with idempotency key {string}")
    public void replayPayment(BigDecimal payAmount, String arrangementUuid, String idempotencyKey) throws Exception {
        submitPayment(payAmount, arrangementUuid, idempotencyKey);
    }

    @When("the client submits a mismatched payment of {bigdecimal} on arrangement {string} with idempotency key {string}")
    public void mismatchedPayment(BigDecimal payAmount, String arrangementUuid, String idempotencyKey) throws Exception {
        submitPayment(payAmount, arrangementUuid, idempotencyKey);
    }

    @When("the client attempts to submit an unauthenticated payment of {bigdecimal} on arrangement {string}")
    public void unauthenticatedPayment(BigDecimal payAmount, String arrangementUuid) throws Exception {
        SubmitPaymentRequestDto dto = new SubmitPaymentRequestDto();
        dto.setArrangementUUID(arrangementUuid);
        dto.setPayAmount(payAmount);
        dto.setPaymentDate(baselineDueDate.withNano(0));
        executePost("/api/v1/payment/loan/submit-payment", dto, "unauth-key");
    }

    @Then("the HTTP response status is {int}")
    public void assertStatus(int expectedStatus) {
        assertEquals(expectedStatus, lastStatus);
    }

    @And("the applied amount is {bigdecimal}")
    public void assertAppliedAmount(BigDecimal expected) {
        assertNotNull(lastJson);
        assertEquals(0, lastJson.get("appliedAmount").decimalValue().compareTo(expected));
    }

    @And("the unapplied suspense amount is {bigdecimal}")
    public void assertSuspenseAmount(BigDecimal expected) {
        assertNotNull(lastJson);
        assertEquals(0, lastJson.get("unappliedSuspenseAmount").decimalValue().compareTo(expected));
    }

    @And("the remaining amount is {bigdecimal}")
    public void assertRemainingAmount(BigDecimal expected) {
        assertNotNull(lastJson);
        assertEquals(0, lastJson.get("updatedRemainingAmount").decimalValue().compareTo(expected));
    }

    @And("the replayed transaction id matches the first payment")
    public void assertReplayTxMatches() {
        assertNotNull(firstTransactionId);
        assertNotNull(lastJson);
        assertEquals(firstTransactionId, lastJson.get("transactionId").asText());
    }

    private void executePost(String uri, Object payload, String idempotencyKey) throws Exception {
        MockHttpServletRequestBuilder request = post(uri)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(payload));
        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey);
        }
        if (authenticated) {
            request.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
        }
        MvcResult result = mockMvc.perform(request).andReturn();
        this.lastStatus = result.getResponse().getStatus();
        String body = result.getResponse().getContentAsString();
        this.lastJson = (body != null && !body.isBlank() && body.trim().startsWith("{"))
            ? objectMapper.readTree(body)
            : null;
    }

    private Properties loadedGatewayProps;
    private Properties loadedLoanPaymentProps;
    private MutablePropertySources envPropertySources;
    private PropertySourcesPropertyResolver envStrictResolver;

    @Given("no secrets in committed files")
    public void verifyNoSecretsInCommittedFiles() throws IOException {
        Path root = locateRepoRoot();
        String compose = Files.readString(root.resolve("docker-compose.yml"));
        assertFalse(compose.contains("${POSTGRES_PASSWORD:-loanpayment}"), "docker-compose.yml must not default POSTGRES_PASSWORD");
        assertTrue(compose.contains("${POSTGRES_PASSWORD:?"), "docker-compose.yml must fail fast on missing POSTGRES_PASSWORD");
        String lpsYml = Files.readString(root.resolve("Loan-Payment-Service/src/main/resources/application.yml"));
        assertFalse(lpsYml.contains("${DB_PASSWORD:loanpayment}"), "application.yml must not embed DB_PASSWORD default");
        String gwYml = Files.readString(root.resolve("Gateway/src/main/resources/application.yml"));
        assertFalse(gwYml.contains("dev-only-unused-placeholder"), "Gateway application.yml must not embed JWT fallback");

        YamlPropertiesFactoryBean lpsYaml = new YamlPropertiesFactoryBean();
        lpsYaml.setResources(new FileSystemResource(root.resolve("Loan-Payment-Service/src/main/resources/application.yml")));
        this.loadedLoanPaymentProps = lpsYaml.getObject();
        assertNotNull(this.loadedLoanPaymentProps);

        YamlPropertiesFactoryBean gwYaml = new YamlPropertiesFactoryBean();
        gwYaml.setResources(new FileSystemResource(root.resolve("Gateway/src/main/resources/application.yml")));
        this.loadedGatewayProps = gwYaml.getObject();
        assertNotNull(this.loadedGatewayProps);
    }

    @When("the services start with env vars for DB, broker, IdP and keys")
    public void startWithEnvVarsForBackingServices() {
        this.envPropertySources = new MutablePropertySources();
        this.envPropertySources.addLast(new PropertiesPropertySource("lps", loadedLoanPaymentProps));
        this.envPropertySources.addLast(new PropertiesPropertySource("gw", loadedGatewayProps));
        this.envPropertySources.addFirst(new MapPropertySource("runtime-env", Map.of(
                "DB_URL", "jdbc:postgresql://env-pg:5432/loanpayment",
                "DB_USERNAME", "env_user",
                "DB_PASSWORD", "env-runtime-db-pass",
                "SPRING_KAFKA_BOOTSTRAP_SERVERS", "env-kafka:9092",
                "KAFKA_SERVERS", "env-kafka:9092",
                "KEYCLOAK_ISSUER_URI", "https://idp.example.internal/realms/loanpayment",
                "KEYCLOAK_JWK_SET_URI", "https://idp.example.internal/realms/loanpayment/protocol/openid-connect/certs",
                "JWT_SECRET", "env-runtime-jwt-signing-key-32-chars",
                "REDIS_HOST", "env-redis",
                "REDIS_PORT", "6379"
        )));
        this.envStrictResolver = new PropertySourcesPropertyResolver(this.envPropertySources);
        this.envStrictResolver.setIgnoreUnresolvableNestedPlaceholders(false);
    }

    @Then("they connect using only those values and fail fast if a required secret is missing")
    public void verifyEnvBindingAndFailFastOnMissingSecret() {
        assertEquals("jdbc:postgresql://env-pg:5432/loanpayment",
                envStrictResolver.getRequiredProperty("spring.datasource.url"));
        assertEquals("env-runtime-db-pass",
                envStrictResolver.getRequiredProperty("spring.datasource.password"));
        assertEquals("env-kafka:9092",
                envStrictResolver.getRequiredProperty("spring.kafka.bootstrap-servers"));
        assertEquals("https://idp.example.internal/realms/loanpayment/protocol/openid-connect/certs",
                envStrictResolver.getRequiredProperty("spring.security.oauth2.resourceserver.jwt.jwk-set-uri"));
        assertEquals("env-runtime-jwt-signing-key-32-chars",
                envStrictResolver.getRequiredProperty("security.jwt.secret"));
        assertEquals("env-redis",
                envStrictResolver.getRequiredProperty("spring.data.redis.host"));

        MutablePropertySources missingSecretSources = new MutablePropertySources();
        missingSecretSources.addLast(new PropertiesPropertySource("lps", loadedLoanPaymentProps));
        missingSecretSources.addLast(new PropertiesPropertySource("gw", loadedGatewayProps));
        PropertySourcesPropertyResolver missingResolver = new PropertySourcesPropertyResolver(missingSecretSources);
        missingResolver.setIgnoreUnresolvableNestedPlaceholders(false);

        IllegalArgumentException dbMissing = assertThrows(IllegalArgumentException.class,
                () -> missingResolver.getRequiredProperty("spring.datasource.password"));
        assertTrue(dbMissing.getMessage().contains("DB_PASSWORD"));
        IllegalArgumentException jwtMissing = assertThrows(IllegalArgumentException.class,
                () -> missingResolver.getRequiredProperty("security.jwt.secret"));
        assertTrue(jwtMissing.getMessage().contains("JWT_SECRET"));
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
