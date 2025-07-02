package com.alico.bankwideservices.events;

import com.alico.bankwideservices.exception.TokenAlreadyRevokedException;
import com.alico.bankwideservices.model.TokenId;
import com.alico.bankwideservices.model.TokenStatus;

import java.time.Instant;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Rich domain model for Token entity that encapsulates both state and behavior
 */
public class Token {
    private final TokenId tokenId;
    private final String subject;
    private final Set<String> roles;
    private final Instant issuedAt;
    private final Instant expiresAt;
    private TokenStatus status;
    private String revocationReason;

    // Constructor for new tokens
    public Token(String subject, Set<String> roles, Instant issuedAt, Instant expiresAt) {
        this.tokenId = new TokenId(UUID.randomUUID().toString());
        this.subject = Objects.requireNonNull(subject, "Subject cannot be null");
        this.roles = new HashSet<>(Objects.requireNonNull(roles, "Roles cannot be null"));
        this.issuedAt = Objects.requireNonNull(issuedAt, "Issued time cannot be null");
        this.expiresAt = Objects.requireNonNull(expiresAt, "Expiry time cannot be null");
        this.status = TokenStatus.ACTIVE;
        
        if (expiresAt.isBefore(issuedAt)) {
            throw new IllegalArgumentException("Expiry time cannot be before issued time");
        }
    }
    
    // Constructor for recreating tokens (from storage)
    public Token(String tokenId, String subject, Set<String> roles, Instant issuedAt, 
                 Instant expiresAt, TokenStatus status, String revocationReason) {
        this.tokenId = new TokenId(tokenId);
        this.subject = subject;
        this.roles = new HashSet<>(roles);
        this.issuedAt = issuedAt;
        this.expiresAt = expiresAt;
        this.status = status;
        this.revocationReason = revocationReason;
    }
    
    // Domain behaviors
    public boolean isValid() {
        return status == TokenStatus.ACTIVE && 
               !isExpired();
    }
    
    public boolean hasPermission(String permission) {
        return roles.contains(permission);
    }
    
    public void revoke(String reason) {
        if (this.status == TokenStatus.REVOKED) {
            throw new TokenAlreadyRevokedException(tokenId.getValue());
        }
        this.status = TokenStatus.REVOKED;
        this.revocationReason = reason;
        
        // Domain event could be created here
    }
    
    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }
    
    // Getters (immutable access to properties)
    public String getTokenId() {
        return tokenId.getValue();
    }
    
    public String getSubject() {
        return subject;
    }
    
    public Set<String> getRoles() {
        return new HashSet<>(roles); // Defensive copy
    }
    
    public Instant getIssuedAt() {
        return issuedAt;
    }
    
    public Instant getExpiresAt() {
        return expiresAt;
    }
    
    public TokenStatus getStatus() {
        return status;
    }
    
    public String getRevocationReason() {
        return revocationReason;
    }
    
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Token token = (Token) o;
        return Objects.equals(tokenId, token.tokenId);
    }
    
    @Override
    public int hashCode() {
        return Objects.hash(tokenId);
    }
}
