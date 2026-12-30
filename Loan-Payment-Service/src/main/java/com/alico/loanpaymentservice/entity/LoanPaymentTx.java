package com.alico.loanpaymentservice.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@Table(name = "loan_payment_tx")
public class LoanPaymentTx {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Many PaymentTx can link to one arrangement
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "arrangement_id")
    private LoanPaymentArrangement arrangement;

    private BigDecimal payAmount;
    private BigDecimal discount;
    private BigDecimal penalty;
    private BigDecimal finalPaidAmount;
    private BigDecimal appliedAmount;
    private BigDecimal suspenseAmount;

    @Column(name = "idempotency_key", unique = true)
    private String idempotencyKey;

    @Column(name = "request_fingerprint", length = 128)
    private String requestFingerprint;

    private String accountId;
    private String currency;

    @Column(name = "reversed", nullable = false)
    private boolean reversed = false;

    @Column(name = "reversal_reference")
    private String reversalReference;

    private LocalDateTime paymentDate;
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}