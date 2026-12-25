package com.alico.gateway.controller;

import com.alico.gateway.GatewayApplication;
import com.alico.gateway.RsaJwksTestHelper;
import com.alico.gateway.auth.JwtTokenService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = GatewayApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles("test")
class OidcControllerTest {

    private static RsaJwksTestHelper jwksHelper;

    @BeforeAll
    static void startJwks() throws Exception {
        jwksHelper = new RsaJwksTestHelper();
    }

    @AfterAll
    static void stopJwks() {
        if (jwksHelper != null) {
            jwksHelper.close();
        }
    }

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", jwksHelper::jwkSetUri);
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", jwksHelper::issuerUri);
    }

    @Autowired
    private TestRestTemplate restTemplate;

    @MockitoBean
    private RedisTemplate<String, JwtTokenService.TokenRecord> redisTemplate;

    @Test
    void testLoginCreatesToken() {
        String url = "/oidc/login?sub=userA&roles=admin";
        ResponseEntity<String> response = restTemplate.postForEntity(url, null, String.class);

        assertEquals(HttpStatus.GONE, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().contains("token_issuance_retired"));
    }
}
