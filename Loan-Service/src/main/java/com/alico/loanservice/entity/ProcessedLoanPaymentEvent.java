package com.alico.loanservice.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "processed_loan_payment_events")
public class ProcessedLoanPaymentEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tx_id", unique = true, nullable = false)
    private Long txId;

    @Column(name = "loan_agreement_uuid")
    private String loanAgreementUUID;
    private BigDecimal appliedAmount;
    private LocalDateTime processedAt;

    public ProcessedLoanPaymentEvent(Long txId, String loanAgreementUUID, BigDecimal appliedAmount) {
        this.txId = txId;
        this.loanAgreementUUID = loanAgreementUUID;
        this.appliedAmount = appliedAmount;
        this.processedAt = LocalDateTime.now();
    }
}
