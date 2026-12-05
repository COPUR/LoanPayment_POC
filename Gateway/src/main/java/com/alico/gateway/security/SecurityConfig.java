package com.alico.gateway.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.SecurityWebFiltersOrder;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    public SecurityWebFilterChain springSecurityFilterChain(ServerHttpSecurity http) {
        http
            .csrf(ServerHttpSecurity.CsrfSpec::disable)
            .authorizeExchange(exchanges -> exchanges
                // Allow actuator, swagger, and OIDC login endpoints; Gateway GlobalFilters handle route JWT enforcement
                .pathMatchers("/actuator/**", "/swagger-ui/**", "/v3/api-docs/**", "/oidc/**").permitAll()
                .anyExchange().permitAll()
            )
            // Envoy / Kong Mesh intercepts requests, does DPoP/JWT validation, and injects X-User-Context
            .addFilterAt(new PreAuthWebFilter(), SecurityWebFiltersOrder.AUTHENTICATION);

        return http.build();
    }
}
