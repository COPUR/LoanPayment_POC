package com.alico.bankwideservices.repository;

import com.alico.bankwideservices.events.Token;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryDomainTokenStore implements DomainTokenStore {

    private final ConcurrentHashMap<String, Token> tokens = new ConcurrentHashMap<>();

    @Override
    public Token save(Token token) {
        tokens.put(token.getTokenId(), token);
        return token;
    }

    @Override
    public Optional<Token> findById(String tokenId) {
        return Optional.ofNullable(tokens.get(tokenId));
    }
}
