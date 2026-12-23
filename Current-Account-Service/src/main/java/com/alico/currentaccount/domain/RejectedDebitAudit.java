package com.alico.currentaccount.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "rejected_debit_audits", schema = "current_account")
@Getter
@Setter
public class RejectedDebitAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "transaction_reference", nullable = false)
    private String transactionReference;

    @Column(name = "account_id", nullable = false, length = 128)
    private String accountId;

    @Column(precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(length = 16)
    private String currency;

    @Column(name = "reason_code", nullable = false, length = 64)
    private String reasonCode;

    @Column(name = "reason_detail", nullable = false, columnDefinition = "TEXT")
    private String reasonDetail;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}
