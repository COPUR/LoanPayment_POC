package com.alico.generaltransactionservices.repository;


import com.alico.generaltransactionservices.model.EventSchema;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Repository for event schemas.
 */
public interface EventSchemaRepository extends JpaRepository<EventSchema, Long> {
    
    /**
     * Finds a schema by event type.
     */
    Optional<EventSchema> findByEventType(String eventType);
}