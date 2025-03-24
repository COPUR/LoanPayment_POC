package com.alico.gateway.auth.filter;

import com.alico.gateway.auth.JwtTokenService;
import com.alico.gateway.auth.service.AuditLogService;
import com.alico.gateway.auth.service.TokenQuotaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.Arrays;
import java.util.List;

/**
 * Comprehensive security filter that handles:
 * - Authentication via JWT
 * - Rate limiting
 * - Audit logging
 * - Path-based security rules
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AuthSecurityFilter implements WebFilter {

    private static final Logger log = LoggerFactory.getLogger(AuthSecurityFilter.class);

    private final JwtTokenService tokenService;
    private final RateLimitService rateLimitService;
    private final AuditLogService auditLogService;
    private final TokenQuotaService quotaService;
    private final List<String> publicPaths = Arrays.asList("/oidc/login", "/public/");

    // Endpoints that don't require authentication
    private final List<String> publicPaths = Arrays.asList(
            "/oidc/login",
            "/oidc/register",
            "/actuator/health",
            "/actuator/info",
            "/v3/api-docs"
    );

    public AuthSecurityFilter(
            JwtTokenService tokenService,
            RateLimitService rateLimitService,
            AuditLogService auditLogService,
            TokenQuotaService quotaService) {
        this.tokenService = tokenService;
        this.rateLimitService = rateLimitService;
        this.auditLogService = auditLogService;
        this.quotaService = quotaService;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        String clientIp = getClientIp(request);
        // Skip authentication for public paths
        if (publicPaths.stream().anyMatch(path::startsWith)) {
            return chain.filter(exchange);
        }


        // Check rate limiting first (applies to all requests)
        if (!rateLimitService.allowRequest(clientIp)) {
            auditLogService.logRateLimitExceeded(exchange, clientIp);
            return rejectWithTooManyRequests(exchange, "Rate limit exceeded");
        }

        // Skip authentication for public paths
        if (isPublicPath(path)) {
            return chain.filter(exchange);
        }

        // Extract token from Authorization header
        String authHeader = request.getHeaders().getFirst("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            auditLogService.logAuthFailure(exchange, "Missing or invalid Authorization header");
            return rejectWithUnauthorized(exchange, "Missing or invalid Authorization header");
        }

        String token = authHeader.substring(7);

        // Validate the token
        if (!tokenService.validateToken(token)) {
            auditLogService.logAuthFailure(exchange, "Invalid or expired token");
            return rejectWithUnauthorized(exchange, "Invalid or expired token");
        }

        // At this point token is valid - enhance request with user info
        String username = tokenService.getSub(token);
        String[] roles = tokenService.getRoles(token);
        String clientId = tokenService.getClientId(token);

        // Create enriched request with user context
        ServerHttpRequest enrichedRequest = request.mutate()
                .header("X-User-Id", username)
                .header("X-User-Roles", String.join(",", roles))
                .header("X-Client-Id", clientId)
                .build();

        // Log successful authentication
        auditLogService.logAuthSuccess(exchange, username, roles);

        // We don't apply quota check here - that happens in the PostRequestFilter
        // after we know the request was successful

        // Continue with the filter chain using the enriched request
        return chain.filter(exchange.mutate().request(enrichedRequest).build());
    }

    private boolean isPublicPath(String path) {
        return publicPaths.stream().anyMatch(path::startsWith);
    }

    private String getClientIp(ServerHttpRequest request) {
        String xForwardedFor = request.getHeaders().getFirst("X-Forwarded-For");
        return xForwardedFor != null ? xForwardedFor.split(",")[0].trim() : "unknown";
    }

    private Mono<Void> rejectWithUnauthorized(ServerWebExchange exchange, String message) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        exchange.getResponse().getHeaders().add("WWW-Authenticate", "Bearer");
        return Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED, message));
    }

    private Mono<Void> rejectWithTooManyRequests(ServerWebExchange exchange, String message) {
        exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        exchange.getResponse().getHeaders().add("Retry-After", "60");
        return Mono.error(new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, message));
    }
}