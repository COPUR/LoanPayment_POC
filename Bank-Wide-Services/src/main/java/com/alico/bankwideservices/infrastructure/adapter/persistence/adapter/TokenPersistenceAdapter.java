package com.alico.bankwideservices.infrastructure.adapter.persistence.adapter;

import com.alico.bankwideservices.domain.model.Token;
import com.alico.bankwideservices.domain.port.out.TokenRepositoryPort;
import com.alico.bankwideservices.infrastructure.adapter.persistence.entity.TokenJpaEntity;
import com.alico.bankwideservices.infrastructure.adapter.persistence.mapper.TokenMapper;
import com.alico.bankwideservices.infrastructure.adapter.persistence.repository.SpringDataTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class TokenPersistenceAdapter implements TokenRepositoryPort {

    private final SpringDataTokenRepository repository;
    private final TokenMapper mapper;

    @Override
    public Token save(Token domain) {
        TokenJpaEntity entity = mapper.toEntity(domain);
        return mapper.toDomain(repository.save(entity));
    }

    @Override
    public Optional<Token> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public void deleteById(Long id) {
        repository.deleteById(id);
    }
}
