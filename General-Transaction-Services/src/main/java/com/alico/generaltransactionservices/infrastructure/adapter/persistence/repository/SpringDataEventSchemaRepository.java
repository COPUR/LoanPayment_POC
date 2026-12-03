package com.alico.generaltransactionservices.infrastructure.adapter.persistence.repository;


import com.alico.generaltransactionservices.infrastructure.adapter.persistence.entity.EventSchemaJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface SpringDataEventSchemaRepository extends JpaRepository<EventSchemaJpaEntity, Long> {
    
    Optional<EventSchemaJpaEntity> findByEventTypeAndVersion(String eventType, String version);
    Optional<EventSchemaJpaEntity> findFirstByEventTypeOrderByVersionDesc(String eventType);
}