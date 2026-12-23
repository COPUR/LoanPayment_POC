package com.alico.bankwideservices.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.NoSuchAlgorithmException;

@Configuration
public class TokenConfig {

    private final OidcProperties oidcProperties;

    public TokenConfig(OidcProperties oidcProperties) {
        this.oidcProperties = oidcProperties;
    }

    @Bean
    public SecretKey jwtSigningKey() {
        String configured = oidcProperties.getToken().getSigningKey();
        if (configured != null && !configured.isBlank()) {
            return new SecretKeySpec(configured.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        }
        try {
            KeyGenerator keyGen = KeyGenerator.getInstance("HmacSHA256");
            keyGen.init(256);
            return keyGen.generateKey();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }

    @Bean
    public JwtDecoder jwtDecoder(
            @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String jwkSetUri) {
        return NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
    }
}
