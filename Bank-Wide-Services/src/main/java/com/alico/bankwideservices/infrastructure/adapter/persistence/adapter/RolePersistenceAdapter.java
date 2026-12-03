package com.alico.bankwideservices.infrastructure.adapter.persistence.adapter;

import com.alico.bankwideservices.domain.model.Role;
import com.alico.bankwideservices.domain.port.out.RoleRepositoryPort;
import com.alico.bankwideservices.infrastructure.adapter.persistence.entity.RoleJpaEntity;
import com.alico.bankwideservices.infrastructure.adapter.persistence.mapper.RoleMapper;
import com.alico.bankwideservices.infrastructure.adapter.persistence.repository.SpringDataRoleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class RolePersistenceAdapter implements RoleRepositoryPort {

    private final SpringDataRoleRepository repository;
    private final RoleMapper mapper;

    @Override
    public Role save(Role domain) {
        RoleJpaEntity entity = mapper.toEntity(domain);
        return mapper.toDomain(repository.save(entity));
    }

    @Override
    public Optional<Role> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public void deleteById(Long id) {
        repository.deleteById(id);
    }
}
