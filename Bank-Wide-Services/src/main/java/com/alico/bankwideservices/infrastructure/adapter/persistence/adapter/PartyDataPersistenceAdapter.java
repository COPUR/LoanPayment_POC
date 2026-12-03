package com.alico.bankwideservices.infrastructure.adapter.persistence.adapter;

import com.alico.bankwideservices.domain.model.PartyData;
import com.alico.bankwideservices.domain.port.out.PartyDataRepositoryPort;
import com.alico.bankwideservices.infrastructure.adapter.persistence.entity.PartyDataJpaEntity;
import com.alico.bankwideservices.infrastructure.adapter.persistence.mapper.PartyDataMapper;
import com.alico.bankwideservices.infrastructure.adapter.persistence.repository.SpringDataPartyDataRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PartyDataPersistenceAdapter implements PartyDataRepositoryPort {

    private final SpringDataPartyDataRepository repository;
    private final PartyDataMapper mapper;

    @Override
    public PartyData save(PartyData domain) {
        PartyDataJpaEntity entity = mapper.toEntity(domain);
        return mapper.toDomain(repository.save(entity));
    }

    @Override
    public Optional<PartyData> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public void deleteById(Long id) {
        repository.deleteById(id);
    }
}
