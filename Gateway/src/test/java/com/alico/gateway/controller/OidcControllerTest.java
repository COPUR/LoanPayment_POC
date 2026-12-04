package com.alico.gateway.controller;

import com.alico.gateway.GatewayApplication;
import com.alico.gateway.auth.JwtTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(classes = GatewayApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class OidcControllerTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private JwtTokenService tokenService;

    @MockBean
    private RedisTemplate<String, JwtTokenService.TokenRecord> redisTemplate;

    private final Map<String, JwtTokenService.TokenRecord> store = new ConcurrentHashMap<>();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setupRedis() {
        store.clear();
        ValueOperations<String, JwtTokenService.TokenRecord> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(anyString())).thenAnswer(inv -> store.get(inv.<String>getArgument(0)));
        doAnswer(inv -> {
            store.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(valueOps).set(anyString(), any(JwtTokenService.TokenRecord.class));
        when(redisTemplate.expire(anyString(), anyLong(), any(TimeUnit.class))).thenReturn(true);
    }

    @Test
    void testLoginCreatesToken() {
        String url = "/oidc/login?sub=userA&roles=admin";
        ResponseEntity<String> response = restTemplate.postForEntity(url, null, String.class);

        assertEquals(200, response.getStatusCode().value());
        String returnedToken = response.getBody();
        assertNotNull(returnedToken, "Should return a token");

        assertTrue(tokenService.validateToken(returnedToken));
        assertEquals("userA", tokenService.getSub(returnedToken));
    }
}
