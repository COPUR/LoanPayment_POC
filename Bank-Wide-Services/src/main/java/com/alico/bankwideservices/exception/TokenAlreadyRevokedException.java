package com.alico.bankwideservices.exception;

/**
 * Domain exception thrown when attempting to revoke an already revoked token
 */
public class TokenAlreadyRevokedException extends RuntimeException {
    
    private final String tokenId;
    
    public TokenAlreadyRevokedException(String tokenId) {
        super("Token with ID " + tokenId + " is already revoked");
        this.tokenId = tokenId;
    }
    
    public String getTokenId() {
        return tokenId;
    }
}
