package com.alico.loanpaymentservice.infrastructure.adapter.persistence.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@Table(name = "loan_payment_tx")
public class LoanPaymentTxJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Many PaymentTx can link to one arrangement
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "arrangement_id")
    private LoanPaymentArrangementJpaEntity arrangement;

    private BigDecimal payAmount;
    private BigDecimal discount;
    private BigDecimal penalty;
    private BigDecimal finalPaidAmount;

    private LocalDateTime paymentDate;
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}