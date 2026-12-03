package com.alico.loanpaymentservice.domain.model;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.math.BigDecimal;

@Getter
@Setter
public class LoanPaymentArrangement {

        private Long id;

        private String arrangementUUID;

    private String loanAgreementUUID;
    private BigDecimal totalAmount;
    private BigDecimal remainingAmount;
    private BigDecimal paidAmount;
    private Integer installmentSize;

    private LocalDateTime expectedPaymentDate;

    @Version
    private Long arrangementVersion; // For concurrency checks

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.paidAmount = BigDecimal.ZERO; // default
        this.remainingAmount = this.totalAmount; // default
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}