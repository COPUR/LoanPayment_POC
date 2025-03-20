package com.alico.bankwideservices.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "oidc")
@Getter
@Setter
public class OidcProperties {
    private TokenProperties token = new TokenProperties();
    private ClientProperties client = new ClientProperties();

    @Getter
    @Setter
    public static class TokenProperties {
        private String signingKey = "YourSecretKeyForSigningJWTTokensShouldBeLongEnough";
        private int accessTokenValiditySeconds = 3600;
        private int refreshTokenValiditySeconds = 86400;
    }

    @Getter
    @Setter
    public static class ClientProperties {
        private boolean defaultConfidential = true;
    }
}