package com.alico.gateway.auth.filter;

import com.alico.gateway.service.AuditLogService;
import com.alico.gateway.service.TokenQuotaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A filter that checks for quota exhaustion and returns appropriate 402 Payment Required
 * responses with additional information for clients
 */
@Component
public class QuotaExceededInterceptor implements GlobalFilter, Ordered {

    private final TokenQuotaService quotaService;
    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;
    
    // Endpoints that don't apply to quota
    private final List<String> nonQuotaPaths = Arrays.asList(
            "/oidc/",
            "/account/",
            "/actuator/",
            "/v3/api-docs"
    );
    
    public QuotaExceededInterceptor(
            TokenQuotaService quotaService,
            AuditLogService auditLogService,
            ObjectMapper objectMapper) {
        this.quotaService = quotaService;
        this.auditLogService = auditLogService;
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        
        // Skip non-quota paths
        if (isNonQuotaPath(path)) {
            return chain.filter(exchange);
        }
        
        // Extract token
        String authHeader = request.getHeaders().getFirst("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return chain.filter(exchange);
        }
        
        String token = authHeader.substring(7);
        
        try {
            // Pre-check quota before proceeding
            if (quotaService.getQuota(token) <= 0) {
                String username = quotaService.getSub(token);
                
                // Log quota exceeded
                auditLogService.logQuotaExceeded(exchange, username);
                
                // Create detailed response
                return createQuotaExceededResponse(exchange, username);
            }
        } catch (Exception e) {
            // Continue the chain if there's an error checking quota
            return chain.filter(exchange);
        }
        
        // Continue normal processing
        return chain.filter(exchange);
    }
    
    private boolean isNonQuotaPath(String path) {
        return nonQuotaPaths.stream().anyMatch(path::startsWith);
    }
    
    private Mono<Void> createQuotaExceededResponse(ServerWebExchange exchange, String username) {
        ServerHttpResponse response = exchange.getResponse();
        
        // Set status code
        response.setStatusCode(HttpStatus.PAYMENT_REQUIRED);
        
        // Set content type
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        
        // Add headers with quota information
        LocalDateTime resetTime = quotaService.getQuotaResetTime(username);
        DateTimeFormatter formatter = DateTimeFormatter.ISO_DATE_TIME;
        response.getHeaders().add("X-Rate-Limit-Remaining", "0");
        response.getHeaders().add("X-Rate-Limit-Reset", resetTime.format(formatter));
        response.getHeaders().add("X-Rate-Limit-Exceeded", "true");
        
        // Include guidance in headers
        response.getHeaders().add("X-Upgrade-Path", "/account/upgrade");
        
        // Create response body
        Map<String, Object> responseBody = new HashMap<>();
        responseBody.put("status", "error");
        responseBody.put("code", "QUOTA_EXCEEDED");
        responseBody.put("message", "API quota exceeded. Please upgrade your plan or wait until your quota resets.");
        responseBody.put("resetTime", resetTime.format(formatter));
        responseBody.put("upgradePath", "/account/upgrade");
        
        try {
            byte[] responseBytes = objectMapper.writeValueAsBytes(responseBody);
            DataBuffer buffer = response.bufferFactory().wrap(responseBytes);
            return response.writeWith(Mono.just(buffer));
        } catch (Exception e) {
            // Fallback to simple response if serialization fails
            String simpleResponse = "{\"status\":\"error\",\"message\":\"API quota exceeded\"}";
            DataBuffer buffer = response.bufferFactory().wrap(
                    simpleResponse.getBytes(StandardCharsets.UTF_8));
            return response.writeWith(Mono.just(buffer));
        }
    }
    
    @Override
    public int getOrder() {
        // This should run before the auth filter but after logging
        return Ordered.HIGHEST_PRECEDENCE + 100;
    }
}