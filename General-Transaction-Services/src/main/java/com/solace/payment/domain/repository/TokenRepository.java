package com.solace.payment.domain.repository;

import com.solace.payment.domain.model.Token;

import java.util.Optional;

/**
 * Repository interface for Token entity persistence
 */
public interface TokenRepository {
    
    /**
     * Save a token
     */
    void save(Token token);
    
    /**
     * Find a token by its ID
     */
    Optional<Token> findById(String tokenId);
    
    /**
     * Delete a token by its ID
     */
    void deleteById(String tokenId);
}
