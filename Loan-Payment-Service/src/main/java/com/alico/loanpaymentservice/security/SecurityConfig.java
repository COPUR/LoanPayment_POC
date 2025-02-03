package com.alico.loanpaymentservice.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.POST, "/payment/loan/arrangement").authenticated()
                .requestMatchers(HttpMethod.PUT, "/payment/loan/arrangement/*").authenticated()
                .requestMatchers(HttpMethod.POST, "/payment/loan/submit-payment").authenticated()
                .requestMatchers(HttpMethod.GET, "/payment/loan/arrangement/*").authenticated()
                .anyRequest().permitAll()
            )
            .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()));

        return http.build();
    }

    /**
     * A simple in-memory JWT decoder. In reality, you'd point to your gateway or key server.
     * For example, load a public key from a file or a JWK set. This is just a placeholder.
     */
    @Bean
    public JwtDecoder jwtDecoder() {
        String fakeSecret = "inside-oranges-token-min-32chars";
        try {
            // For a real implementation, use a public key or JWK
            return NimbusJwtDecoder.withSecretKey(
                org.springframework.security.crypto.factory.PasswordEncoderFactories
                .createDelegatingPasswordEncoder()
                .encode(fakeSecret).getBytes()
            ).build();
        } catch (Exception e) {
            throw new BadCredentialsException("Invalid JWT setup", e);
        }
    }
}