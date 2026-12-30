package com.alico.loanpaymentservice.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.math.BigDecimal;

@Entity
@Getter
@Setter
@Table(name = "loan_payment_arrangements")
public class LoanPaymentArrangement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "arrangement_uuid", unique = true)
    private String arrangementUUID;

    @Column(name = "loan_agreement_uuid")
    private String loanAgreementUUID;
    private BigDecimal totalAmount;
    private BigDecimal remainingAmount;
    private BigDecimal paidAmount;
    @Column(name = "unapplied_suspense", nullable = false)
    private BigDecimal unappliedSuspense = BigDecimal.ZERO;
    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "USD";
    private Integer installmentSize;

    private LocalDateTime expectedPaymentDate;

    @Version
    private Long arrangementVersion; // For concurrency checks

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.paidAmount = BigDecimal.ZERO; // default
        this.remainingAmount = this.totalAmount; // default
        this.unappliedSuspense = BigDecimal.ZERO;
        if (this.currency == null || this.currency.isBlank()) {
            this.currency = "USD";
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}