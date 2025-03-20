package com.alico.bankwideservices.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

@Configuration
public class TokenConfig {

    private final OidcProperties oidcProperties;

    public TokenConfig(OidcProperties oidcProperties) {
        this.oidcProperties = oidcProperties;
    }

    @Bean
    public SecretKey jwtSigningKey() {
        // Get the key from properties
        byte[] key = oidcProperties.getToken().getSigningKey().getBytes();
        return new SecretKeySpec(key, "HmacSHA256");
    }

    @Bean
    public JwtDecoder jwtDecoder(SecretKey secretKey) {
        return NimbusJwtDecoder.withSecretKey(secretKey).build();
    }
}