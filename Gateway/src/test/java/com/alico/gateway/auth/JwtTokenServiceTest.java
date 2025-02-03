package com.alico.gateway.auth;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JwtTokenServiceTest {

    private JwtTokenService jwtTokenService;

    @BeforeEach
    void setup() {
        jwtTokenService = new JwtTokenService();
    }

    @Test
    void testGetOrCreateToken_NewUser() {
        String sub = "user123";
        String[] roles = { "admin", "customer" };

        // first call => creates new token
        String token = jwtTokenService.getOrCreateToken(sub, roles);
        assertNotNull(token);

        // second call => should return same token if not expired
        String token2 = jwtTokenService.getOrCreateToken(sub, roles);
        assertEquals(token, token2);
    }

    @Test
    void testValidateToken() {
        String sub = "testUser";
        String[] roles = { "sudo" };
        String token = jwtTokenService.getOrCreateToken(sub, roles);

        assertTrue(jwtTokenService.validateToken(token));
        assertEquals(sub, jwtTokenService.getSub(token));
        String[] fetchedRoles = jwtTokenService.getRoles(token);
        assertArrayEquals(roles, fetchedRoles);
    }

    @Test
    void testInvalidToken() {
        String invalidToken = "abc.def.ghi";
        assertFalse(jwtTokenService.validateToken(invalidToken));
        // optionally test that getSub(...) with invalid token throws error
        assertThrows(SignatureException.class, () -> {
            jwtTokenService.getSub(invalidToken);
        });
    }
}