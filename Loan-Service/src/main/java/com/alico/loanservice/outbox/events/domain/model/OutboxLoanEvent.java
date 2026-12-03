package com.alico.loanservice.outbox.events.domain.model;


import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class OutboxLoanEvent {

        private Long id;

    private String aggregateType; // e.g., "LOAN_AGREEMENT"
    private String aggregateId;   // e.g., agreementUUID
    private String eventType;     // e.g., "CREATED", "UPDATED", "DELETED"

    private String payload;       // JSON or data about the event

    private LocalDateTime createdAt;
    private Boolean published = false;

    public void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}