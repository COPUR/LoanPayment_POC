package com.alico.loanservice.entity;

import com.alico.loanservice.validation.ValidInstallments;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "loan_agreement")
public class LoanAgreement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="agreement_uuid", unique = true, nullable = false)
    private String agreementUUID; // for idempotency or external reference

    private BigDecimal interestRate;
    private String loanProductType;
    private BigDecimal loanServiceFees;
    private String payeeCif;
    @ValidInstallments
    private Integer installments;
    private BigDecimal loanAmount;
    @Version
    private Long loanVersion;   // for optimistic concurrency




    @Enumerated(EnumType.STRING)
    private LoanAgreementStatus enumLoanAgreementStatus;

    @Enumerated(EnumType.STRING)
    private LoanCurrency loanCurrency;

    @Enumerated(EnumType.STRING)
    @Column(name = "delinquency_status", nullable = false)
    private DelinquencyStatus delinquencyStatus = DelinquencyStatus.CURRENT;

    @Column(name = "days_past_due", nullable = false)
    private Integer daysPastDue = 0;

    @Column(name = "accrued_interest", nullable = false, precision = 19, scale = 2)
    private BigDecimal accruedInterest = BigDecimal.ZERO;

    @Column(name = "disbursed_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal disbursedAmount = BigDecimal.ZERO;

    @Column(name="creation_timestamp")
    private LocalDateTime creationTimestamp = LocalDateTime.now();
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;


}