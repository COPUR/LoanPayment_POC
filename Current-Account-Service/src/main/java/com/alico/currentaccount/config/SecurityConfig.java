package com.alico.currentaccount.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Current-Account-Service OAuth 2.1 Resource Server security configuration (deny-by-default + Keycloak RBAC).
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public JwtDecoder jwtDecoder(
            @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String jwkSetUri) {
        return NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtDecoder jwtDecoder) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/actuator/health", "/actuator/info", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/accounts")
                        .hasAnyRole("LOAN_OFFICER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/accounts/**")
                        .hasAnyRole("CUSTOMER", "LOAN_OFFICER", "COLLECTIONS", "ADMIN")
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/accounts/*/debits",
                                "/api/v1/accounts/reversals",
                                "/api/v1/accounts/transfers")
                        .hasAnyRole("CUSTOMER", "LOAN_OFFICER", "COLLECTIONS", "ADMIN")
                        .anyRequest().authenticated()
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt
                                .decoder(jwtDecoder)
                                .jwtAuthenticationConverter(jwtAuthenticationConverter())));
        return http.build();
    }

    @Bean
    public Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter() {
        return new Converter<>() {
            @Override
            public AbstractAuthenticationToken convert(Jwt jwt) {
                Set<String> normalized = new LinkedHashSet<>();
                addRoles(normalized, jwt.getClaim("roles"));
                Object realmAccessObj = jwt.getClaim("realm_access");
                if (realmAccessObj instanceof Map<?, ?> realmAccess) {
                    addRoles(normalized, realmAccess.get("roles"));
                }
                List<GrantedAuthority> authorities = normalized.stream()
                        .<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                        .toList();
                return new JwtAuthenticationToken(jwt, authorities, jwt.getSubject());
            }
        };
    }

    private static void addRoles(Set<String> target, Object claim) {
        if (claim instanceof Collection<?> col) {
            for (Object entry : col) {
                if (entry == null) {
                    continue;
                }
                String value = entry.toString().trim().toUpperCase();
                if (value.startsWith("ROLE_")) {
                    value = value.substring(5);
                }
                if (!value.isEmpty()) {
                    target.add(value);
                }
            }
        }
    }
}
