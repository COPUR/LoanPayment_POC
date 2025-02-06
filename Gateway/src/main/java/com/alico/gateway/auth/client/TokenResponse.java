package com.alico.gateway.auth.client;

import lombok.Data;

@Data
public class TokenResponse {
    private String token;      // the JWT
    private String tokenType;  // e.g. "Bearer"
    private long expiresIn;    // optional
    // etc.
}