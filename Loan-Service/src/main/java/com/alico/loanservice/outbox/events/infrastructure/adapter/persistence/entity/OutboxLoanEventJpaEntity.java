package com.alico.loanservice.outbox.events.infrastructure.adapter.persistence.entity;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "outbox_events")
public class OutboxLoanEventJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String aggregateType; // e.g., "LOAN_AGREEMENT"
    private String aggregateId;   // e.g., agreementUUID
    private String eventType;     // e.g., "CREATED", "UPDATED", "DELETED"

    @Lob
    private String payload;       // JSON or data about the event

    private LocalDateTime createdAt;
    private Boolean published = false;

    @PrePersist
    public void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}