package com.alico.bankwideservices;

import com.alico.bankwideservices.entity.oidc.RoleEntity;
import com.alico.bankwideservices.repository.RoleRepository;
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
        rsaKey = new RSAKeyGenerator(2048).keyID("bankwide-test-kid").generate();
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
    private RoleRepository roleRepo;

    @Test
    void retiresTokenIssuanceAndEnforcesKeycloakJwksRbac() throws Exception {
        if (roleRepo.findByRoleName("CUSTOMER").isEmpty()) {
            RoleEntity role = new RoleEntity();
            role.setRoleName("CUSTOMER");
            role.setDescription("Customer role");
            roleRepo.save(role);
        }
        mockMvc.perform(post("/auth/v1/login")
                        .header("username", "demo-customer")
                        .header("password", "unused")
                        .header("deviceId", "dev-1")
                        .header("deviceType", "WEB"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.error").value("token_issuance_retired"));

        mockMvc.perform(post("/auth/v1/refresh")
                        .header("refreshToken", "r1")
                        .header("deviceId", "dev-1"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.error").value("token_issuance_retired"));

        String payload = "{\"httpMethod\":\"GET\",\"path\":\"/api/v1/loan/test-" + UUID.randomUUID() + "\",\"roleNames\":[\"CUSTOMER\"]}";

        // Anonymous request rejected (401)
        mockMvc.perform(post("/authorization/v1/api-resources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized());

        // CUSTOMER RS256 token rejected on ADMIN endpoint (403)
        String customerToken = signToken("demo-customer", List.of("CUSTOMER"));
        mockMvc.perform(post("/authorization/v1/api-resources")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden());

        // ADMIN RS256 token accepted (200)
        String adminToken = signToken("demo-admin", List.of("ADMIN"));
        mockMvc.perform(post("/authorization/v1/api-resources")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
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
