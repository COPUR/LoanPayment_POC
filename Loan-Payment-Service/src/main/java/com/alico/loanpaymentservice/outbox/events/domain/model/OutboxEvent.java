package com.alico.loanpaymentservice.outbox.events.domain.model;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/// 
/// This table holds "unpublished" events. Once published to Kafka, it is marked published=true.
///  
@Getter
@Setter
public class OutboxEvent  {

        private Long id;

    // e.g., "PAYMENT_ARRANGEMENT", "PAYMENT_TX", etc.
    private String aggregateType;

    // e.g., arrangementUUID or paymentTxId
    private String aggregateId;

    // "CREATED", "UPDATED", "PAYMENT_SUBMITTED", etc.
    private String eventType;

    private String payloadJson;  // The actual data (JSON)

    private Boolean published = false;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}