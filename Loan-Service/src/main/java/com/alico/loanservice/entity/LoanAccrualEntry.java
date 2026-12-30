package com.alico.loanservice.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "loan_accrual_ledger")
@Getter
@Setter
public class LoanAccrualEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agreement_uuid", nullable = false)
    private String agreementUUID;

    @Column(name = "business_date", nullable = false)
    private LocalDate businessDate;

    @Column(name = "accrued_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal accruedAmount;

    @Column(name = "day_count_convention", nullable = false, length = 32)
    private String dayCountConvention = "ACTUAL_365";

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
    }
}
