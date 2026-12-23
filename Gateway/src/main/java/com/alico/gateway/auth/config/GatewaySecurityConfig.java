package com.alico.gateway.auth.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.server.SecurityWebFilterChain;
import reactor.core.publisher.Mono;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gateway OAuth 2.1 Resource Server security configuration backed by Keycloak JWKS.
 */
@Configuration
@EnableWebFluxSecurity
public class GatewaySecurityConfig {

    @Bean
    public ReactiveJwtDecoder reactiveJwtDecoder(
            @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String jwkSetUri) {
        return NimbusReactiveJwtDecoder.withJwkSetUri(jwkSetUri).build();
    }

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(
            ServerHttpSecurity http,
            ReactiveJwtDecoder reactiveJwtDecoder) {
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .authorizeExchange(exchanges -> exchanges
                        .pathMatchers("/actuator/health", "/actuator/info", "/actuator/prometheus",
                                "/v3/api-docs/**", "/oidc/**").permitAll()
                        .pathMatchers(HttpMethod.POST,
                                "/api/v1/loan-payment/thresholds/**",
                                "/loan-payment/thresholds/**",
                                "/authorization/v1/api-resources/**").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.PUT,
                                "/api/v1/loan-payment/thresholds/**",
                                "/loan-payment/thresholds/**").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.DELETE,
                                "/api/v1/loan-payment/thresholds/**",
                                "/loan-payment/thresholds/**").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.POST, "/api/v1/loan/**", "/loan/**").hasAnyRole("LOAN_OFFICER", "ADMIN")
                        .pathMatchers(HttpMethod.PUT, "/api/v1/loan/**", "/loan/**").hasAnyRole("LOAN_OFFICER", "ADMIN")
                        .pathMatchers(HttpMethod.GET,
                                "/api/v1/loan/**", "/loan/**",
                                "/api/v1/loan-payment/thresholds/**", "/loan-payment/thresholds/**")
                        .hasAnyRole("CUSTOMER", "LOAN_OFFICER", "ADMIN")
                        .pathMatchers("/api/v1/payment/**", "/payment/**")
                        .hasAnyRole("CUSTOMER", "LOAN_OFFICER", "COLLECTIONS", "ADMIN")
                        .pathMatchers(HttpMethod.POST, "/api/v1/accounts")
                        .hasAnyRole("LOAN_OFFICER", "ADMIN")
                        .pathMatchers("/api/v1/accounts/**", "/api/v1/payment-executions/**")
                        .hasAnyRole("CUSTOMER", "LOAN_OFFICER", "COLLECTIONS", "ADMIN")
                        .anyExchange().authenticated()
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt
                                .jwtDecoder(reactiveJwtDecoder)
                                .jwtAuthenticationConverter(gatewayJwtAuthConverter())))
                .build();
    }

    @Bean
    public Converter<Jwt, Mono<AbstractAuthenticationToken>> gatewayJwtAuthConverter() {
        return jwt -> {
            List<GrantedAuthority> authorities = extractRoles(jwt).stream()
                    .<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                    .toList();
            return Mono.just(new JwtAuthenticationToken(jwt, authorities, jwt.getSubject()));
        };
    }

    /**
     * Extract normalized uppercase role names from Keycloak realm_access.roles and top-level roles claims.
     */
    public static List<String> extractRoles(Jwt jwt) {
        Set<String> normalized = new LinkedHashSet<>();
        Object rolesClaim = jwt.getClaim("roles");
        if (rolesClaim instanceof Collection<?> col) {
            for (Object entry : col) {
                addNormalizedRole(normalized, entry);
            }
        }
        Object realmAccessObj = jwt.getClaim("realm_access");
        if (realmAccessObj instanceof Map<?, ?> realmAccess) {
            Object realmRoles = realmAccess.get("roles");
            if (realmRoles instanceof Collection<?> col) {
                for (Object entry : col) {
                    addNormalizedRole(normalized, entry);
                }
            }
        }
        return List.copyOf(normalized);
    }

    private static void addNormalizedRole(Set<String> target, Object rawRole) {
        if (rawRole == null) {
            return;
        }
        String value = rawRole.toString().trim().toUpperCase();
        if (value.startsWith("ROLE_")) {
            value = value.substring(5);
        }
        if (!value.isEmpty()) {
            target.add(value);
        }
    }
}
