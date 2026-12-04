package com.alico.gateway.auth.service;

import com.alico.gateway.auth.JwtTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TokenQuotaServiceTest {

    private JwtTokenService tokenService;
    private ReactiveRedisTemplate<String, Object> redisTemplate;
    private ReactiveValueOperations<String, Object> valueOps;
    private AuditLogService auditLogService;
    private TokenQuotaService quotaService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        tokenService = mock(JwtTokenService.class);
        redisTemplate = mock(ReactiveRedisTemplate.class);
        valueOps = mock(ReactiveValueOperations.class);
        auditLogService = mock(AuditLogService.class);

        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.set(anyString(), any())).thenReturn(Mono.just(true));
        when(redisTemplate.expire(anyString(), any(Duration.class))).thenReturn(Mono.just(true));

        quotaService = new TokenQuotaService(tokenService, redisTemplate, auditLogService, 100);
    }

    @Test
    void delegatesQuotaAndSubAndFetchesResetTime() {
        when(tokenService.getQuota("tok")).thenReturn(42);
        when(tokenService.getSub("tok")).thenReturn("alice");
        String resetIso = LocalDateTime.of(2027, 1, 1, 0, 0).toString();
        when(valueOps.get("quota:reset:alice")).thenReturn(Mono.just(resetIso));

        assertEquals(42, quotaService.getQuota("tok"));
        assertEquals("alice", quotaService.getSub("tok"));
        assertEquals(LocalDateTime.parse(resetIso), quotaService.getQuotaResetTime("alice"));
    }

    @Test
    void checkAndDecrementQuotaUpdatesHeadersWhenAvailable() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/loan/1").build());
        when(tokenService.validateToken("tok")).thenReturn(true);
        when(tokenService.decrementQuota("tok")).thenReturn(true);
        when(tokenService.getQuota("tok")).thenReturn(9);
        when(tokenService.getSub("tok")).thenReturn("alice");
        when(valueOps.get("quota:reset:alice")).thenReturn(Mono.empty());

        assertTrue(quotaService.checkAndDecrementQuota("tok", exchange));
        assertEquals("9", exchange.getResponse().getHeaders().getFirst("X-Rate-Limit-Remaining"));
        assertNotNull(exchange.getResponse().getHeaders().getFirst("X-Rate-Limit-Reset"));
        verify(auditLogService).logSuccessfulApiCall(exchange, "alice", 9);
    }

    @Test
    void checkAndDecrementQuotaRejectsInvalidOrExhaustedTokens() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/loan/1").build());
        when(tokenService.validateToken("bad")).thenReturn(false);
        assertFalse(quotaService.checkAndDecrementQuota("bad", exchange));

        when(tokenService.validateToken("empty")).thenReturn(true);
        when(tokenService.decrementQuota("empty")).thenReturn(false);
        when(tokenService.getSub("empty")).thenReturn("bob");
        when(valueOps.get("quota:reset:bob")).thenReturn(Mono.empty());

        assertFalse(quotaService.checkAndDecrementQuota("empty", exchange));
        assertEquals("0", exchange.getResponse().getHeaders().getFirst("X-Rate-Limit-Remaining"));
        assertEquals("true", exchange.getResponse().getHeaders().getFirst("X-Rate-Limit-Exceeded"));
        verify(auditLogService).logQuotaExceeded(exchange, "bob");
    }

    @Test
    void resetQuotaAndHandleQuotaExceededWorkAsExpected() {
        quotaService.resetQuota("alice", 250);
        verify(valueOps).set("quota:alice", 250);

        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/loan/1").build());
        when(valueOps.get("quota:reset:alice")).thenReturn(Mono.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> quotaService.handleQuotaExceeded(exchange, "alice").block());
        assertEquals(HttpStatus.PAYMENT_REQUIRED, ex.getStatusCode());
        assertEquals("/account/upgrade", exchange.getResponse().getHeaders().getFirst("X-Upgrade-Path"));
    }
}
