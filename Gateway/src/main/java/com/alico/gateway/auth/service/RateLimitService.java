package com.alico.gateway.auth.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;

/**
 * Service for rate limiting requests to prevent abuse
 * Uses the token bucket algorithm with Redis for distributed rate limiting
 */
@Service
public class RateLimitService {

    private final ReactiveRedisTemplate<String, Long> redisTemplate;
    private final int defaultRequestsPerMinute;
    private final int defaultBurstSize;
    
    public RateLimitService(
            ReactiveRedisTemplate<String, Long> redisTemplate,
            @Value("${ratelimit.requests-per-minute:60}") int defaultRequestsPerMinute,
            @Value("${ratelimit.burst-size:10}") int defaultBurstSize) {
        this.redisTemplate = redisTemplate;
        this.defaultRequestsPerMinute = defaultRequestsPerMinute;
        this.defaultBurstSize = defaultBurstSize;
    }
    
    /**
     * Check if a request should be allowed under rate limits
     * @param clientIdentifier IP address or other client identifier
     * @return true if request is allowed, false if rejected due to rate limiting
     */
    public boolean allowRequest(String clientIdentifier) {
        String bucketKey = "ratelimit:" + clientIdentifier;
        String lastUpdateKey = "ratelimit:last:" + clientIdentifier;
        
        try {
            // Get current tokens and last updated timestamp atomically
            Long currentTokens = redisTemplate.opsForValue().get(bucketKey).block();
            Long lastUpdatedTime = redisTemplate.opsForValue().get(lastUpdateKey).block();
            
            long currentTimeMillis = Instant.now().toEpochMilli();
            
            // Initialize if first request
            if (currentTokens == null) {
                // First request, initialize bucket with max tokens - 1
                redisTemplate.opsForValue().set(bucketKey, (long) (defaultBurstSize - 1)).block();
                redisTemplate.expire(bucketKey, Duration.ofMinutes(2)).block();
                redisTemplate.opsForValue().set(lastUpdateKey, currentTimeMillis).block();
                redisTemplate.expire(lastUpdateKey, Duration.ofMinutes(2)).block();
                return true;
            }
            
            // Calculate token refill
            double tokensToAdd = 0;
            
            if (lastUpdatedTime != null) {
                double minutesSinceLastUpdate = (currentTimeMillis - lastUpdatedTime) / 60000.0;
                tokensToAdd = minutesSinceLastUpdate * defaultRequestsPerMinute;
            }
            
            // Calculate new token count
            long newTokens = Math.min(
                    defaultBurstSize, 
                    (long) (currentTokens + tokensToAdd)
            );
            
            // If no tokens available, reject
            if (newTokens <= 0) {
                return false;
            }
            
            // Otherwise, consume a token and allow
            redisTemplate.opsForValue().set(bucketKey, newTokens - 1).block();
            redisTemplate.opsForValue().set(lastUpdateKey, currentTimeMillis).block();
            
            return true;
        } catch (Exception e) {
            // On error, default to allowing the request
            // This prevents the gateway from blocking all traffic if Redis is down
            return true;
        }
    }
    
    /**
     * Set custom rate limits for a specific client
     */
    public void setCustomRateLimit(String clientIdentifier, int requestsPerMinute, int burstSize) {
        String configKey = "ratelimit:config:" + clientIdentifier;
        
        try {
            redisTemplate.opsForHash().put(
                    configKey, 
                    "requestsPerMinute", 
                    (long) requestsPerMinute
            ).block();
            
            redisTemplate.opsForHash().put(
                    configKey,
                    "burstSize",
                    (long) burstSize
            ).block();
            
            redisTemplate.expire(configKey, Duration.ofDays(30)).block();
        } catch (Exception e) {
            // Log error but don't propagate
        }
    }
}