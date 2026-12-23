package com.alico.gateway.auth.filter;

import com.alico.gateway.auth.config.GatewaySecurityConfig;
import com.alico.gateway.auth.service.AuditLogService;
import com.alico.gateway.auth.service.TokenQuotaService;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Optional;

/**
 * Gateway security filter enforcing rate limiting, cryptographic Keycloak JWT validation,
 * header anti-spoofing, and audit logging prior to downstream routing.
 */
@Component
@Order(-150)
public class AuthSecurityFilter implements WebFilter {

    private final ReactiveJwtDecoder jwtDecoder;
    private final RateLimitService rateLimitService;
    private final AuditLogService auditLogService;
    private final TokenQuotaService quotaService;

    private final List<String> publicPaths = List.of(
            "/oidc/",
            "/public/",
            "/actuator/health",
            "/actuator/info",
            "/actuator/prometheus",
            "/v3/api-docs"
    );

    public AuthSecurityFilter(
            ReactiveJwtDecoder jwtDecoder,
            RateLimitService rateLimitService,
            AuditLogService auditLogService,
            TokenQuotaService quotaService) {
        this.jwtDecoder = jwtDecoder;
        this.rateLimitService = rateLimitService;
        this.auditLogService = auditLogService;
        this.quotaService = quotaService;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        String clientIp = getClientIp(request);

        if (isPublicPath(path)) {
            return chain.filter(exchange);
        }

        if (!rateLimitService.allowRequest(clientIp)) {
            auditLogService.logRateLimitExceeded(exchange, clientIp);
            return rejectWithTooManyRequests(exchange, "Rate limit exceeded");
        }

        String authHeader = request.getHeaders().getFirst("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            auditLogService.logAuthFailure(exchange, "Missing or invalid Authorization header");
            return rejectWithUnauthorized(exchange, "Missing or invalid Authorization header");
        }

        String token = authHeader.substring(7);

        return jwtDecoder.decode(token)
                .map(Optional::of)
                .onErrorReturn(Optional.empty())
                .flatMap(optJwt -> {
                    if (optJwt.isEmpty()) {
                        auditLogService.logAuthFailure(exchange, "Invalid or expired token");
                        return rejectWithUnauthorized(exchange, "Invalid or expired token");
                    }
                    var jwt = optJwt.get();
                    String username = jwt.getSubject() != null ? jwt.getSubject() : "unknown";
                    String[] roles = GatewaySecurityConfig.extractRoles(jwt).toArray(String[]::new);
                    String clientId = jwt.getClaimAsString("azp") != null
                            ? jwt.getClaimAsString("azp")
                            : (jwt.getClaimAsString("client_id") != null ? jwt.getClaimAsString("client_id") : "keycloak");

                    ServerHttpRequest enrichedRequest = request.mutate()
                            .headers(headers -> {
                                headers.remove("X-User-Id");
                                headers.remove("X-User-Roles");
                                headers.remove("X-Client-Id");
                                headers.add("X-User-Id", username);
                                headers.add("X-User-Roles", String.join(",", roles));
                                headers.add("X-Client-Id", clientId);
                            })
                            .build();

                    auditLogService.logAuthSuccess(exchange, username, roles);
                    return chain.filter(exchange.mutate().request(enrichedRequest).build());
                });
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
