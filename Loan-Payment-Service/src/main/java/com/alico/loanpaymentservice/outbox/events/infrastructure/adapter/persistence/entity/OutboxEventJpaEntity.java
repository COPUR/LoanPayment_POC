package com.alico.loanpaymentservice.outbox.events.infrastructure.adapter.persistence.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/// 
/// This table holds "unpublished" events. Once published to Kafka, it is marked published=true.
///  
@Entity
@Getter
@Setter
@Table(name = "outbox_events")
public class OutboxEventJpaEntity  {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // e.g., "PAYMENT_ARRANGEMENT", "PAYMENT_TX", etc.
    private String aggregateType;

    // e.g., arrangementUUID or paymentTxId
    private String aggregateId;

    // "CREATED", "UPDATED", "PAYMENT_SUBMITTED", etc.
    private String eventType;

    @Lob
    private String payloadJson;  // The actual data (JSON)

    private Boolean published = false;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist
    public void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}