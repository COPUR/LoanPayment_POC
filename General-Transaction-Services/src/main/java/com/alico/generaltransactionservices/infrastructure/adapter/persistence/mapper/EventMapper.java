package com.alico.generaltransactionservices.infrastructure.adapter.persistence.mapper;

import com.alico.generaltransactionservices.domain.model.Event;
import com.alico.generaltransactionservices.infrastructure.adapter.persistence.entity.EventJpaEntity;
import org.springframework.stereotype.Component;

@Component
public class EventMapper {

    public Event toDomain(EventJpaEntity entity) {
        if (entity == null) {
            return null;
        }
        return Event.builder()
                .id(entity.getId())
                .eventType(entity.getEventType())
                .eventKey(entity.getEventKey())
                .payload(entity.getPayload())
                .createdAt(entity.getCreatedAt())
                .status(entity.getStatus())
                .build();
    }

    public EventJpaEntity toEntity(Event domain) {
        if (domain == null) {
            return null;
        }
        EventJpaEntity entity = new EventJpaEntity();
        entity.setId(domain.getId());
        entity.setEventType(domain.getEventType());
        entity.setEventKey(domain.getEventKey());
        entity.setPayload(domain.getPayload());
        entity.setCreatedAt(domain.getCreatedAt());
        entity.setStatus(domain.getStatus());
        return entity;
    }
}
