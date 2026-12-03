package com.alico.generaltransactionservices.infrastructure.adapter.persistence.mapper;

import com.alico.generaltransactionservices.domain.model.EventSchema;
import com.alico.generaltransactionservices.infrastructure.adapter.persistence.entity.EventSchemaJpaEntity;
import org.springframework.stereotype.Component;

@Component
public class EventSchemaMapper {

    public EventSchema toDomain(EventSchemaJpaEntity entity) {
        if (entity == null) {
            return null;
        }
        return EventSchema.builder()
                .id(entity.getId())
                .eventType(entity.getEventType())
                .version(entity.getVersion())
                .schemaJson(entity.getSchemaJson())
                .description(entity.getDescription())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    public EventSchemaJpaEntity toEntity(EventSchema domain) {
        if (domain == null) {
            return null;
        }
        EventSchemaJpaEntity entity = new EventSchemaJpaEntity();
        entity.setId(domain.getId());
        entity.setEventType(domain.getEventType());
        entity.setVersion(domain.getVersion());
        entity.setSchemaJson(domain.getSchemaJson());
        entity.setDescription(domain.getDescription());
        entity.setCreatedAt(domain.getCreatedAt());
        entity.setUpdatedAt(domain.getUpdatedAt());
        return entity;
    }
}
