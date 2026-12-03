package com.alico.generaltransactionservices.domain.port.out;

import com.alico.generaltransactionservices.domain.model.EventSchema;
import java.util.Optional;

public interface EventSchemaRepositoryPort {
    EventSchema save(EventSchema schema);
    Optional<EventSchema> findByEventTypeAndVersion(String eventType, String version);
    Optional<EventSchema> findFirstByEventTypeOrderByVersionDesc(String eventType);
    Optional<EventSchema> findByEventType(String eventType); // To support legacy method
}
