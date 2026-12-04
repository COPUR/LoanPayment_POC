package com.alico.bankwideservices.repository;

import com.alico.bankwideservices.events.Token;

import java.util.Optional;

/**
 * Persistence port for the domain Token model, which is keyed by a string token id.
 * Distinct from {@link TokenRepository}, which stores {@code OidcTokenEntity} rows with a Long id.
 */
public interface DomainTokenStore {

    Token save(Token token);

    Optional<Token> findById(String tokenId);
}
