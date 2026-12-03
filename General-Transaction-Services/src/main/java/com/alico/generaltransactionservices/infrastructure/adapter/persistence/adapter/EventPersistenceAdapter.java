package com.alico.generaltransactionservices.infrastructure.adapter.persistence.adapter;

import com.alico.generaltransactionservices.domain.model.Event;
import com.alico.generaltransactionservices.domain.port.out.EventRepositoryPort;
import com.alico.generaltransactionservices.infrastructure.adapter.persistence.entity.EventJpaEntity;
import com.alico.generaltransactionservices.infrastructure.adapter.persistence.mapper.EventMapper;
import com.alico.generaltransactionservices.infrastructure.adapter.persistence.repository.SpringDataEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class EventPersistenceAdapter implements EventRepositoryPort {

    private final SpringDataEventRepository repository;
    private final EventMapper mapper;

    @Override
    public Event save(Event event) {
        EventJpaEntity entity = mapper.toEntity(event);
        EventJpaEntity savedEntity = repository.save(entity);
        return mapper.toDomain(savedEntity);
    }

    @Override
    public List<Event> findByStatus(String status) {
        return repository.findByStatus(status)
                .stream()
                .map(mapper::toDomain)
                .collect(Collectors.toList());
    }
}
