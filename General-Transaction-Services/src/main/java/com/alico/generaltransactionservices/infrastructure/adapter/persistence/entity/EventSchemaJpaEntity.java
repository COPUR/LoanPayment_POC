package com.alico.generaltransactionservices.infrastructure.adapter.persistence.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.LocalDateTime;

/// 
/// Represents a registered event schema.
///  
@Entity
@Table(name = "event_schemas")
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class EventSchemaJpaEntity {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(nullable = false, unique = true)
    private String eventType;
    
    @Column(nullable = false)
    private String version;
    
    @Lob
    @Column(nullable = false)
    private String schemaJson;
    
    private String description;
    
    @Column(nullable = false)
    private LocalDateTime createdAt;
    
    @Column(nullable = false)
    private LocalDateTime updatedAt;
}
