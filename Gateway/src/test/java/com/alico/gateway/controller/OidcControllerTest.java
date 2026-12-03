package com.alico.gateway.controller;

import com.alico.gateway.GatewayApplication;
import com.alico.gateway.auth.JwtTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = GatewayApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class OidcControllerTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private JwtTokenService tokenService;

    @Test
    void testLoginCreatesToken() {
        // test POST /oidc/login?sub=userA&roles=admin
        String url = "/oidc/login?sub=userA&roles=admin";
        ResponseEntity<String> response = restTemplate.postForEntity(url, null, String.class);

        assertEquals(200, response.getStatusCodeValue());
        String returnedToken = response.getBody();
        assertNotNull(returnedToken, "Should return a token");

        // verify the token is valid
        assertTrue(tokenService.validateToken(returnedToken));
        assertEquals("userA", tokenService.getSub(returnedToken));
    }
}