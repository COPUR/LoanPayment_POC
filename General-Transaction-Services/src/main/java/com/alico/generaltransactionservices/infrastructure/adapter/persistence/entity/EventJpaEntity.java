package com.alico.generaltransactionservices.infrastructure.adapter.persistence.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@Table(name="transaction_events")
public class EventJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String eventType;   // e.g. "PaymentInitiated", "TradeFinanceRequest", "CrossBorderPayment"
    private String eventKey;    // optional: correlation or business key
    @Lob
    private String payload;     // JSON payload
    private LocalDateTime createdAt;
    private String status;      // "NEW", "PROCESSED", "FAILED", etc.

    @PrePersist
    public void onCreate() {
        this.createdAt = LocalDateTime.now();
        if (status == null) {
            status = "NEW";
        }
    }
}