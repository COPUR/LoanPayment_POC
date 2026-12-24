package com.alico.gateway.auth;

import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class JwtTokenServiceTest {

    private static final String TEST_SECRET = "unit-test-hmac-signing-key-32bytes!!";

    private JwtTokenService jwtTokenService;
    private Map<String, JwtTokenService.TokenRecord> store;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setup() {
        store = new HashMap<>();
        RedisTemplate<String, JwtTokenService.TokenRecord> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, JwtTokenService.TokenRecord> valueOps = mock(ValueOperations.class);

        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(anyString())).thenAnswer(inv -> store.get(inv.<String>getArgument(0)));
        doAnswer(inv -> {
            store.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(valueOps).set(anyString(), any(JwtTokenService.TokenRecord.class));
        when(redisTemplate.expire(anyString(), anyLong(), any(TimeUnit.class))).thenReturn(true);
        when(redisTemplate.delete(anyString())).thenAnswer(inv -> store.remove(inv.<String>getArgument(0)) != null);

        jwtTokenService = new JwtTokenService(redisTemplate, TEST_SECRET, 24, 100, "BankAPI");
    }

    @Test
    void testGetOrCreateToken_NewUser() {
        String sub = "user123";
        String[] roles = { "admin", "customer" };

        String token = jwtTokenService.getOrCreateToken(sub, roles);
        assertNotNull(token);

        String token2 = jwtTokenService.getOrCreateToken(sub, roles);
        assertEquals(token, token2);
    }

    @Test
    void testValidateTokenAndClaimsAndQuotaAndRevoke() {
        String sub = "testUser";
        String[] roles = { "sudo" };
        String token = jwtTokenService.getOrCreateToken(sub, roles, "client-a");

        assertTrue(jwtTokenService.validateToken(token));
        assertEquals(sub, jwtTokenService.getSub(token));
        assertEquals("client-a", jwtTokenService.getClientId(token));
        assertArrayEquals(roles, jwtTokenService.getRoles(token));
        assertEquals(100, jwtTokenService.getQuota(token));

        assertTrue(jwtTokenService.decrementQuota(token));
        assertEquals(99, jwtTokenService.getQuota(token));

        jwtTokenService.revokeToken(token);
        assertFalse(jwtTokenService.validateToken(token));
    }

    @Test
    void testInvalidToken() {
        String validToken = jwtTokenService.getOrCreateToken("user1", new String[]{"customer"});
        int sigStart = validToken.lastIndexOf('.') + 1;
        char flipped = validToken.charAt(sigStart) == 'A' ? 'B' : 'A';
        String invalidToken = validToken.substring(0, sigStart) + flipped + validToken.substring(sigStart + 1);
        assertFalse(jwtTokenService.validateToken(invalidToken));
        assertThrows(JwtException.class, () -> jwtTokenService.getSub(invalidToken));
    }

    @Test
    @SuppressWarnings("unchecked")
    void failsFastWhenRequiredJwtSecretIsMissingOrBlank() {
        RedisTemplate<String, JwtTokenService.TokenRecord> redisTemplate = mock(RedisTemplate.class);
        assertThrows(IllegalStateException.class,
                () -> new JwtTokenService(redisTemplate, "", 24, 100, "BankAPI"));
        assertThrows(IllegalStateException.class,
                () -> new JwtTokenService(redisTemplate, "   ", 24, 100, "BankAPI"));
        assertThrows(IllegalStateException.class,
                () -> new JwtTokenService(redisTemplate, null, 24, 100, "BankAPI"));
    }
}
