package com.alico.loanservice;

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
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class KeycloakOAuth2SecurityTest extends AbstractPostgresTest {

    private static RSAKey rsaKey;
    private static HttpServer jwksServer;

    @BeforeAll
    static void startJwksServer() throws Exception {
        rsaKey = new RSAKeyGenerator(2048).keyID("loan-service-test-kid").generate();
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

    @Test
    void enforcesDenyByDefaultAndKeycloakRolesAcrossLoanEndpoints() throws Exception {
        String uuid = "kc-loan-" + UUID.randomUUID();
        String loanBody = """
                {
                  "agreementUUID": "%s",
                  "loanProductType": "PERSONAL",
                  "interestRate": 5.5,
                  "loanServiceFees": 50.0,
                  "payeeCif": "CIF-KC-01",
                  "loanAmount": 10000.00,
                  "installments": 12,
                  "enumLoanAgreementStatus": "ACTIVE",
                  "loanCurrency": "USD",
                  "loanVersion": 0
                }
                """.formatted(uuid);

        mockMvc.perform(post("/api/v1/loan")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loanBody))
                .andExpect(status().isUnauthorized());

        String customerToken = signToken("demo-customer", List.of("CUSTOMER"));
        mockMvc.perform(post("/api/v1/loan")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loanBody))
                .andExpect(status().isForbidden());

        String officerToken = signToken("demo-officer", List.of("LOAN_OFFICER"));
        mockMvc.perform(post("/api/v1/loan")
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loanBody))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/loan/{loanId}", uuid)
                        .header("Authorization", "Bearer " + customerToken)
                        .param("object", "agreement"))
                .andExpect(status().isOk());
    }

    private static String signToken(String subject, List<String> roles) throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .jwtID(UUID.randomUUID().toString())
                .subject(subject)
                .issuer("http://keycloak/realms/loanpayment")
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300)))
                .claim("realm_access", Map.of("roles", roles))
                .build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(rsaKey.getKeyID()).build(),
                claims);
        jwt.sign(new RSASSASigner(rsaKey));
        return jwt.serialize();
    }
}
