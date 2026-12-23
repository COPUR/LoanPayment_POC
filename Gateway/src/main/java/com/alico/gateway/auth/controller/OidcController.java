package com.alico.gateway.auth.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Retired local OIDC endpoint; token issuance is handled exclusively by Keycloak OAuth 2.1.
 */
@RestController
@RequestMapping("/oidc")
public class OidcController {

    private final String issuerUri;

    public OidcController(@Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri:http://localhost:8091/realms/loanpayment}") String issuerUri) {
        this.issuerUri = issuerUri;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, String>> login(
            @RequestParam(required = false) String sub,
            @RequestParam(name = "roles", required = false) String[] roles) {
        return ResponseEntity.status(HttpStatus.GONE).body(Map.of(
                "error", "token_issuance_retired",
                "error_description", "Gateway local token issuance is retired; obtain OAuth 2.1 tokens from Keycloak.",
                "issuer_uri", issuerUri
        ));
    }
}
