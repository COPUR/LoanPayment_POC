package com.alico.gateway.auth;

import com.alico.gateway.auth.filter.RateLimitService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

public class RateLimitServiceTest {

    @Mock
    private ReactiveRedisTemplate<String, Long> redisTemplate;

    @Mock
    private ReactiveValueOperations<String, Long> valueOperations;

    @InjectMocks
    private RateLimitService rateLimitService;

    @BeforeEach
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    public void testAllowRequest_FirstRequest() {
        String clientIdentifier = "client1";
        when(valueOperations.get(anyString())).thenReturn(Mono.empty());
        when(valueOperations.set(anyString(), anyLong())).thenReturn(Mono.empty());
        when(redisTemplate.expire(anyString(), any(Duration.class))).thenReturn(Mono.empty());

        StepVerifier.create(rateLimitService.allowRequest(clientIdentifier))
                .expectNextMatches(result -> result == true)
                .verifyComplete();
    }

    @Test
    public void testAllowRequest_QuotaExceeded() {
        String clientIdentifier = "client2";
        when(valueOperations.get("ratelimit:" + clientIdentifier)).thenReturn(Mono.just(0L));
        when(valueOperations.get("ratelimit:last:" + clientIdentifier)).thenReturn(Mono.just(Instant.now().toEpochMilli()));

        StepVerifier.create(rateLimitService.allowRequest(clientIdentifier))
                .expectNextMatches(result -> result == false)
                .verifyComplete();
    }

    @Test
    public void testAllowRequest_WithinQuota() {
        String clientIdentifier = "client3";
        when(valueOperations.get("ratelimit:" + clientIdentifier)).thenReturn(Mono.just(5L));
        when(valueOperations.get("ratelimit:last:" + clientIdentifier)).thenReturn(Mono.just(Instant.now().toEpochMilli()));
        when(valueOperations.set(anyString(), anyLong())).thenReturn(Mono.empty());

        StepVerifier.create(rateLimitService.allowRequest(clientIdentifier))
                .expectNextMatches(result -> result == true)
                .verifyComplete();
    }
}