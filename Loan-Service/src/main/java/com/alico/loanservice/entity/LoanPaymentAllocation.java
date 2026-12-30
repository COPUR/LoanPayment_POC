package com.alico.loanservice.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "loan_payment_allocations")
@Getter
@Setter
public class LoanPaymentAllocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "transaction_reference", nullable = false, unique = true)
    private String transactionReference;

    @Column(name = "agreement_uuid", nullable = false)
    private String agreementUUID;

    @Column(name = "installment_number")
    private Integer installmentNumber;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "total_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "fee_allocated", nullable = false, precision = 19, scale = 2)
    private BigDecimal feeAllocated = BigDecimal.ZERO;

    @Column(name = "interest_allocated", nullable = false, precision = 19, scale = 2)
    private BigDecimal interestAllocated = BigDecimal.ZERO;

    @Column(name = "principal_allocated", nullable = false, precision = 19, scale = 2)
    private BigDecimal principalAllocated = BigDecimal.ZERO;

    @Column(name = "suspense_allocated", nullable = false, precision = 19, scale = 2)
    private BigDecimal suspenseAllocated = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "installment_status", nullable = false, length = 32)
    private InstallmentStatus installmentStatus;

    @Column(name = "request_fingerprint", nullable = false, length = 128)
    private String requestFingerprint;

    @Column(name = "reversed", nullable = false)
    private boolean reversed = false;

    @Column(name = "reversal_reference")
    private String reversalReference;

    @Column(name = "payment_date", nullable = false)
    private LocalDate paymentDate;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
    }
}
