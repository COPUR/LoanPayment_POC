package com.alico.bankwideservices.service;

import com.alico.bankwideservices.events.Token;
import com.alico.bankwideservices.repository.TokenRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

/**
 * Domain service for token management
 */
public class TokenService {
    
    private final TokenRepository tokenRepository;
    
    public TokenService(TokenRepository tokenRepository) {
        this.tokenRepository = tokenRepository;
    }
    
    /**
     * Create a new token
     */
    public Token createToken(String subject, Set<String> roles, int validityInSeconds) {
        Instant now = Instant.now();
        Instant expiryTime = now.plusSeconds(validityInSeconds);
        
        Token token = new Token(subject, roles, now, expiryTime);
        tokenRepository.save(token);
        
        return token;
    }
    
    /**
     * Validate a token
     */
    public boolean validateToken(String tokenId) {
        Optional<Token> tokenOpt = tokenRepository.findById(tokenId);
        return tokenOpt.isPresent() && tokenOpt.get().isValid();
    }
    
    /**
     * Check if a token has a specific permission
     */
    public boolean hasPermission(String tokenId, String permission) {
        Optional<Token> tokenOpt = tokenRepository.findById(tokenId);
        return tokenOpt.isPresent() && 
               tokenOpt.get().isValid() && 
               tokenOpt.get().hasPermission(permission);
    }
    
    /**
     * Revoke a token
     */
    public void revokeToken(String tokenId, String reason) {
        Optional<Token> tokenOpt = tokenRepository.findById(tokenId);
        
        if (tokenOpt.isPresent()) {
            Token token = tokenOpt.get();
            token.revoke(reason);
            tokenRepository.save(token);
        } else {
            throw new IllegalArgumentException("Token not found: " + tokenId);
        }
    }
    
    /**
     * Get token details
     */
    public Optional<Token> getToken(String tokenId) {
        return tokenRepository.findById(tokenId);
    }
}
