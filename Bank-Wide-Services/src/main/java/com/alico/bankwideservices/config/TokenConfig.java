package com.alico.bankwideservices.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

@Configuration
public class TokenConfig {
    
    @Bean
    public SecretKey jwtSigningKey() {
        // In production, this should be securely stored and managed
        // Consider using a key management service
        byte[] key = "YourSecretKeyForSigningJWTTokensShouldBeLongEnough".getBytes();
        return new SecretKeySpec(key, "HmacSHA256");
    }
    
    @Bean
    public JwtDecoder jwtDecoder(SecretKey secretKey) {
        return NimbusJwtDecoder.withSecretKey(secretKey).build();
    }
}