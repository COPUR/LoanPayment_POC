package com.solace.payment.domain.events;

import com.solace.payment.domain.model.Token;

import java.time.Instant;

/**
 * Domain event representing a token revocation
 */
public class TokenRevokedEvent {
    
    private final String tokenId;
    private final String subject;
    private final String reason;
    private final Instant revokedAt;
    
    public TokenRevokedEvent(Token token, String reason) {
        this.tokenId = token.getTokenId();
        this.subject = token.getSubject();
        this.reason = reason;
        this.revokedAt = Instant.now();
    }
    
    public String getTokenId() {
        return tokenId;
    }
    
    public String getSubject() {
        return subject;
    }
    
    public String getReason() {
        return reason;
    }
    
    public Instant getRevokedAt() {
        return revokedAt;
    }
}
