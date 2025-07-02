package com.alico.bankwideservices.model;

import java.util.Objects;

/**
 * Value Object representing the token identifier
 */
public class TokenId {
    private final String value;
    
    public TokenId(String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Token ID cannot be null or empty");
        }
        this.value = value;
    }
    
    public String getValue() {
        return value;
    }
    
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        TokenId tokenId = (TokenId) o;
        return Objects.equals(value, tokenId.value);
    }
    
    @Override
    public int hashCode() {
        return Objects.hash(value);
    }
    
    @Override
    public String toString() {
        return value;
    }
}
