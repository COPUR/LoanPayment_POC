package com.alico.generaltransactionservices.infrastructure.adapter.persistence.adapter;

import com.alico.generaltransactionservices.domain.model.EventSchema;
import com.alico.generaltransactionservices.domain.port.out.EventSchemaRepositoryPort;
import com.alico.generaltransactionservices.infrastructure.adapter.persistence.entity.EventSchemaJpaEntity;
import com.alico.generaltransactionservices.infrastructure.adapter.persistence.mapper.EventSchemaMapper;
import com.alico.generaltransactionservices.infrastructure.adapter.persistence.repository.SpringDataEventSchemaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class EventSchemaPersistenceAdapter implements EventSchemaRepositoryPort {

    private final SpringDataEventSchemaRepository repository;
    private final EventSchemaMapper mapper;

    @Override
    public EventSchema save(EventSchema schema) {
        EventSchemaJpaEntity entity = mapper.toEntity(schema);
        EventSchemaJpaEntity savedEntity = repository.save(entity);
        return mapper.toDomain(savedEntity);
    }

    @Override
    public Optional<EventSchema> findByEventTypeAndVersion(String eventType, String version) {
        return repository.findByEventTypeAndVersion(eventType, version)
                .map(mapper::toDomain);
    }

    @Override
    public Optional<EventSchema> findFirstByEventTypeOrderByVersionDesc(String eventType) {
        return repository.findFirstByEventTypeOrderByVersionDesc(eventType)
                .map(mapper::toDomain);
    }

    @Override
    public Optional<EventSchema> findByEventType(String eventType) {
        return repository.findFirstByEventTypeOrderByVersionDesc(eventType)
                .map(mapper::toDomain);
    }
}
