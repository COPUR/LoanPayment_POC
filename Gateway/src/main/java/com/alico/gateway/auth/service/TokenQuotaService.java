package com.alico.gateway.auth.service;

import com.alico.gateway.auth.JwtTokenService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Service to manage API usage quotas
 * - Tracks and limits API calls per token/user
 * - Provides quota check/decrement operations
 * - Handles quota reset and management
 */
@Service
public class TokenQuotaService {

    private static final Logger log = LoggerFactory.getLogger(TokenQuotaService.class);
    
    private final JwtTokenService tokenService;
    private final ReactiveRedisTemplate<String, Object> redisTemplate;
    private final AuditLogService auditLogService;
    private final int defaultQuota;
    
    public TokenQuotaService(
            JwtTokenService tokenService,
            ReactiveRedisTemplate<String, Object> redisTemplate,
            AuditLogService auditLogService,
            @Value("${api.default-quota:100}") int defaultQuota) {
        this.tokenService = tokenService;
        this.redisTemplate = redisTemplate;
        this.auditLogService = auditLogService;
        this.defaultQuota = defaultQuota;
    }
    
    /**
     * Check if a user has quota available and decrement if available
     * Only called after successful API calls (in PostRequestFilter)
     * @return true if quota was available and decremented, false if quota exhausted
     */
    public boolean checkAndDecrementQuota(String token, ServerWebExchange exchange) {
        try {
            // Check token validity first
            if (!tokenService.validateToken(token)) {
                return false;
            }
            
            // Decrement quota
            boolean hasQuota = tokenService.decrementQuota(token);
            
            if (!hasQuota) {
                String username = tokenService.getSub(token);
                auditLogService.logQuotaExceeded(exchange, username);
                
                // Find when quotas will reset
                LocalDateTime resetTime = getQuotaResetTime(username);
                
                // Add quota headers to response
                addQuotaHeaders(exchange, 0, resetTime);
                
                return false;
            }
            
            // Get updated quota info
            int remainingQuota = tokenService.getQuota(token);
            String username = tokenService.getSub(token);
            
            // Add quota headers to response
            LocalDateTime resetTime = getQuotaResetTime(username);
            addQuotaHeaders(exchange, remainingQuota, resetTime);
            
            // Log successful API call with quota decrement
            auditLogService.logSuccessfulApiCall(exchange, username, remainingQuota);
            
            return true;
        } catch (Exception e) {
            log.error("Error checking quota: {}", e.getMessage());
            return true; // Default to allowing if there's an error
        }
    }
    
    /**
     * Reset a user's quota to the specified amount
     */
    public void resetQuota(String username, int newQuota) {
        try {
            String quotaKey = "quota:" + username;
            redisTemplate.opsForValue().set(quotaKey, newQuota)
                    .then(redisTemplate.expire(quotaKey, Duration.ofDays(30)))
                    .subscribe();
            
            // Set reset time
            String resetKey = "quota:reset:" + username;
            LocalDateTime nextMonth = LocalDateTime.now().plusMonths(1).withDayOfMonth(1).withHour(0).withMinute(0);
            redisTemplate.opsForValue().set(resetKey, nextMonth.toString())
                    .then(redisTemplate.expire(resetKey, Duration.ofDays(60)))
                    .subscribe();
            
            log.info("Reset quota for user {} to {}", username, newQuota);
        } catch (Exception e) {
            log.error("Error resetting quota: {}", e.getMessage());
        }
    }
    
    public int getQuota(String token) {
        return tokenService.getQuota(token);
    }

    public String getSub(String token) {
        return tokenService.getSub(token);
    }

    /**
     * Get when a user's quota will reset
     */
    public LocalDateTime getQuotaResetTime(String username) {
        try {
            String resetKey = "quota:reset:" + username;
            String resetTimeStr = (String) redisTemplate.opsForValue().get(resetKey).block();
            
            if (resetTimeStr != null) {
                return LocalDateTime.parse(resetTimeStr);
            } else {
                // Default to first day of next month
                LocalDateTime nextMonth = LocalDateTime.now().plusMonths(1).withDayOfMonth(1).withHour(0).withMinute(0);
                
                // Store for future reference
                redisTemplate.opsForValue().set(resetKey, nextMonth.toString())
                        .then(redisTemplate.expire(resetKey, Duration.ofDays(60)))
                        .subscribe();
                
                return nextMonth;
            }
        } catch (Exception e) {
            log.error("Error getting quota reset time: {}", e.getMessage());
            // Default to first day of next month
            return LocalDateTime.now().plusMonths(1).withDayOfMonth(1).withHour(0).withMinute(0);
        }
    }
    
    /**
     * Add quota information to response headers
     */
    private void addQuotaHeaders(ServerWebExchange exchange, int remainingQuota, LocalDateTime resetTime) {
        DateTimeFormatter formatter = DateTimeFormatter.ISO_DATE_TIME;
        
        exchange.getResponse().getHeaders().add("X-Rate-Limit-Remaining", String.valueOf(remainingQuota));
        exchange.getResponse().getHeaders().add("X-Rate-Limit-Reset", resetTime.format(formatter));
        
        if (remainingQuota <= 0) {
            exchange.getResponse().getHeaders().add("X-Rate-Limit-Exceeded", "true");
        }
    }
    
    /**
     * Handle quota exceeded cases with proper response
     */
    public Mono<Void> handleQuotaExceeded(ServerWebExchange exchange, String username) {
        exchange.getResponse().setStatusCode(HttpStatus.PAYMENT_REQUIRED);
        
        LocalDateTime resetTime = getQuotaResetTime(username);
        addQuotaHeaders(exchange, 0, resetTime);
        
        // Include guidance in headers
        exchange.getResponse().getHeaders().add("X-Upgrade-Path", "/account/upgrade");
        
        return Mono.error(new ResponseStatusException(
                HttpStatus.PAYMENT_REQUIRED, 
                "API quota exceeded. Please upgrade your plan or wait until your quota resets."));
    }
}