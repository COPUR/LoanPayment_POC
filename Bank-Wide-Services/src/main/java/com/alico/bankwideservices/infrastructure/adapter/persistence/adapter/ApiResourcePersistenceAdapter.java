package com.alico.bankwideservices.infrastructure.adapter.persistence.adapter;

import com.alico.bankwideservices.domain.model.ApiResource;
import com.alico.bankwideservices.domain.port.out.ApiResourceRepositoryPort;
import com.alico.bankwideservices.infrastructure.adapter.persistence.entity.ApiResourceJpaEntity;
import com.alico.bankwideservices.infrastructure.adapter.persistence.mapper.ApiResourceMapper;
import com.alico.bankwideservices.infrastructure.adapter.persistence.repository.SpringDataApiResourceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ApiResourcePersistenceAdapter implements ApiResourceRepositoryPort {

    private final SpringDataApiResourceRepository repository;
    private final ApiResourceMapper mapper;

    @Override
    public ApiResource save(ApiResource domain) {
        ApiResourceJpaEntity entity = mapper.toEntity(domain);
        return mapper.toDomain(repository.save(entity));
    }

    @Override
    public Optional<ApiResource> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public void deleteById(Long id) {
        repository.deleteById(id);
    }
}
