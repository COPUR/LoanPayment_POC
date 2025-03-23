package com.alico.gateway.auth.service;

import com.alico.gateway.service.AuditLogService;
import com.alico.gateway.service.TokenQuotaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Arrays;
import java.util.List;

/**
 * Post-request filter that runs after the backend service has processed the request
 * Used to:
 * - Apply quota decrements only for successful requests
 * - Log successful API calls
 * - Add quota information to response headers
 */
@Component
public class PostRequestFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(PostRequestFilter.class);
    
    private final TokenQuotaService quotaService;
    
    // Endpoints that don't apply to quota
    private final List<String> nonQuotaPaths = Arrays.asList(
            "/oidc/",
            "/account/",
            "/actuator/",
            "/v3/api-docs"
    );
    
    public PostRequestFilter(TokenQuotaService quotaService) {
        this.quotaService = quotaService;
    }
    
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        // Continue the chain first, then process after the response
        return chain.filter(exchange)
                .then(Mono.defer(() -> processResponse(exchange)));
    }
    
    private Mono<Void> processResponse(ServerWebExchange exchange) {
        String path = exchange.getRequest().getURI().getPath();
        ServerHttpResponse response = exchange.getResponse();
        HttpStatus statusCode = response.getStatusCode();
        
        // Skip non-successful responses - we only count successful API calls against quota
        if (statusCode == null || !statusCode.is2xxSuccessful()) {
            return Mono.empty();
        }
        
        // Skip paths that don't count against quota
        if (isNonQuotaPath(path)) {
            return Mono.empty();
        }
        
        // Get auth token from the request 
        ServerHttpRequest request = exchange.getRequest();
        String authHeader = request.getHeaders().getFirst("Authorization");
        
        // Skip if no auth header or if not a Bearer token
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return Mono.empty();
        }
        
        String token = authHeader.substring(7);
        
        // Check and decrement quota
        boolean hasQuota = quotaService.checkAndDecrementQuota(token, exchange);
        
        // If quota exhausted, we're still allowing this request through 
        // (since it already completed successfully), but we're logging it 
        // and future requests will be rejected
        if (!hasQuota) {
            log.warn("Quota exceeded but allowing completed request for path: {}", path);
        }
        
        return Mono.empty();
    }
    
    private boolean isNonQuotaPath(String path) {
        return nonQuotaPaths.stream().anyMatch(path::startsWith);
    }
    
    @Override
    public int getOrder() {
        // This filter should run after the main filter chain
        return Ordered.LOWEST_PRECEDENCE - 1;
    }
}