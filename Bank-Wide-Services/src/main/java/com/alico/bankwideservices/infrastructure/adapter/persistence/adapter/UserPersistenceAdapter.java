package com.alico.bankwideservices.infrastructure.adapter.persistence.adapter;

import com.alico.bankwideservices.domain.model.User;
import com.alico.bankwideservices.domain.port.out.UserRepositoryPort;
import com.alico.bankwideservices.infrastructure.adapter.persistence.entity.UserJpaEntity;
import com.alico.bankwideservices.infrastructure.adapter.persistence.mapper.UserMapper;
import com.alico.bankwideservices.infrastructure.adapter.persistence.repository.SpringDataUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class UserPersistenceAdapter implements UserRepositoryPort {

    private final SpringDataUserRepository repository;
    private final UserMapper mapper;

    @Override
    public User save(User domain) {
        UserJpaEntity entity = mapper.toEntity(domain);
        return mapper.toDomain(repository.save(entity));
    }

    @Override
    public Optional<User> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public void deleteById(Long id) {
        repository.deleteById(id);
    }
}
