package com.alico.bankwideservices.domain.port.out;

import com.alico.bankwideservices.domain.model.Token;

public interface TokenRepositoryPort {
    Token save(Token domain);
    java.util.Optional<Token> findById(Long id);
    void deleteById(Long id);
}
