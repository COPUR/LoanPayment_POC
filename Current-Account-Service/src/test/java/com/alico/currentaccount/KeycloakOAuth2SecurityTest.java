package com.alico.currentaccount;

import com.alico.currentaccount.repository.AccountPostingRepository;
import com.alico.currentaccount.repository.CurrentAccountRepository;
import com.alico.currentaccount.repository.OutboxEventRepository;
import com.alico.currentaccount.repository.RejectedDebitAuditRepository;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class KeycloakOAuth2SecurityTest extends AbstractPostgresTest {

    private static RSAKey rsaKey;
    private static HttpServer jwksServer;

    @BeforeAll
    static void startJwksServer() throws Exception {
        rsaKey = new RSAKeyGenerator(2048).keyID("cas-test-kid").generate();
        String jwks = new JWKSet(rsaKey.toPublicJWK()).toString();
        jwksServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        jwksServer.createContext("/realms/loanpayment/protocol/openid-connect/certs", exchange -> {
            byte[] bytes = jwks.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        jwksServer.start();
    }

    @AfterAll
    static void stopJwksServer() {
        if (jwksServer != null) {
            jwksServer.stop(0);
        }
    }

    @DynamicPropertySource
    static void registerJwks(DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                () -> "http://127.0.0.1:" + jwksServer.getAddress().getPort()
                        + "/realms/loanpayment/protocol/openid-connect/certs");
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CurrentAccountRepository accountRepo;
    @Autowired
    private AccountPostingRepository postingRepo;
    @Autowired
    private RejectedDebitAuditRepository auditRepo;
    @Autowired
    private OutboxEventRepository outboxRepo;

    @BeforeEach
    void cleanDb() {
        outboxRepo.deleteAll();
        auditRepo.deleteAll();
        postingRepo.deleteAll();
        accountRepo.deleteAll();
    }

    @Test
    void anonymousIs401CustomerCannotCreate403OfficerCreates201WithRealRs256Jwt() throws Exception {
        String createBody = "{\"accountId\":\"ACC-KC-1\",\"customerId\":\"C-KC\",\"currency\":\"USD\",\"initialBalance\":250.00}";

        mockMvc.perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isUnauthorized());

        String customerToken = signToken(
                "cust-sub",
                Arrays.asList(null, "  ", "role_customer"),
                Map.of("roles", List.of("CUSTOMER")));
        mockMvc.perform(post("/api/v1/accounts")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isForbidden());

        String officerToken = signToken("officer-sub", List.of("ROLE_LOAN_OFFICER"), null);
        mockMvc.perform(post("/api/v1/accounts")
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountId").value("ACC-KC-1"));

        mockMvc.perform(get("/api/v1/accounts/ACC-KC-1")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(250.00));
    }

    private static String signToken(String subject, List<String> directRoles, Map<String, Object> realmAccess)
            throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder()
                .jwtID(UUID.randomUUID().toString())
                .subject(subject)
                .issuer("http://keycloak/realms/loanpayment")
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300)));
        if (directRoles != null) {
            builder.claim("roles", directRoles);
        }
        if (realmAccess != null) {
            builder.claim("realm_access", realmAccess);
        }
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(rsaKey.getKeyID()).build(),
                builder.build());
        jwt.sign(new RSASSASigner(rsaKey));
        return jwt.serialize();
    }
}
