package com.alico.loanpaymentservice.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;

@Configuration
public class SecurityConfig {
/*
Typical OIDC <Bearer> JWT token structure is below:
{
  "exp": 1712345678,
  "iat": 1712341234,
  "sub": "fdaf-gadg-1234-5678",
  "iss": "https://my-oidc-provider/realms/demo",
  "realm_access": {
    "roles": ["admin", "sudo","user"]
  },
  "scope": "openid profile email",
  "aud": "loanpaymentservice",
  "roles": ["CUSTOMER", "REPRESENTATIVE, "B2B_API" , "ADMIN"]
}


 */


    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health", "/v3/api-docs/**", "/swagger-ui/**").permitAll()
                // JWT Bearer authentication enforced on both v1 and legacy loan-payment endpoints
                .requestMatchers("/api/v1/payment/loan/**", "/payment/loan/**").authenticated()
                // Loan Payment threshold endpoints: ADMIN for mutations, authenticated for reads
                .requestMatchers(HttpMethod.POST, "/api/v1/loan-payment/thresholds/**", "/loan-payment/thresholds/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/v1/loan-payment/thresholds/**", "/loan-payment/thresholds/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/v1/loan-payment/thresholds/**", "/loan-payment/thresholds/**").authenticated()
                .anyRequest().authenticated()
            )
            // Enable OAuth2 Resource Server for Bearer JWT
            .oauth2ResourceServer(oauth2 -> oauth2
                    .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
            );
        return http.build();
    }

    /**
     * For an OIDC environment, we expect the token to contain
     * roles in a certain claim. E.g., Keycloak often stores them in `realm_access.roles`.
     * This method configures how to read that claim and map to ROLE_ authorities.
     */
    @Bean
    public Converter<Jwt, ? extends AbstractAuthenticationToken> jwtAuthenticationConverter() {
        // We create a converter that delegates to a default converter,
        // then optionally merges in additional roles from e.g. `realm_access`.
        JwtGrantedAuthoritiesConverter defaultGrantedAuthorities = new JwtGrantedAuthoritiesConverter();
        // By default, JwtGrantedAuthoritiesConverter looks for "scope" or "scp" claims for "SCOPE_".
        // We can set a custom authority prefix or claim if needed:
        defaultGrantedAuthorities.setAuthorityPrefix("ROLE_");
        defaultGrantedAuthorities.setAuthoritiesClaimName("roles");
        // e.g. if your OIDC provider puts roles in a "roles" claim

        return new Converter<>() {
            @Override
            public AbstractAuthenticationToken convert(Jwt jwt) {
                // 1) get default scope-based authorities
                Collection<GrantedAuthority> grantedAuthorities =
                        defaultGrantedAuthorities.convert(jwt);

                // 2) Optionally parse realm_access or other custom claim
                // example for Keycloak's "realm_access":
                Map<String, Object> realmAccess = jwt.getClaim("realm_access");
                if (realmAccess != null && realmAccess.containsKey("roles")) {
                    Collection<String> realmRoles = (Collection<String>)realmAccess.get("roles");
                    for (String r : realmRoles) {
                        grantedAuthorities.add(new SimpleGrantedAuthority("ROLE_" + r.toUpperCase()));
                    }
                }

                // 3) Build authentication token
                return new JwtAuthenticationToken(jwt, grantedAuthorities);
            }
        };
    }

    /**
     * For production, set a jwkSetUri from your OIDC provider
     * (ex: Keycloak, Auth0, Okta).
     *
     * Possibly also set signature algorithms, etc.HmacSHA256
     */

    @Bean
    public JwtDecoder jwtDecoder(
            @Value("${security.jwt.secret:ORANGES_ARE_STRONG_TEST_SECRET_KEY_256}") String jwtSecret) {
        SecretKey secretKey = new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        return NimbusJwtDecoder.withSecretKey(secretKey).build();
    }
}