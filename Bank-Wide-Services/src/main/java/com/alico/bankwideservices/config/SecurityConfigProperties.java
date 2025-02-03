package com.alico.bankwideservices.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class SecurityConfigProperties {
    @Value("${app.security.enabled:true}")
    private boolean securityEnabled;

    public boolean isSecurityEnabled() {
        return securityEnabled;
    }
}