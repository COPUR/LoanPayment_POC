package com.alico.loanservice.domain.model;

import com.alico.loanservice.entity.LoanAgreementStatus;
import com.alico.loanservice.entity.LoanCurrency;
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
public class LoanAgreement {

    private Long id;

    private String agreementUUID; // for idempotency or external reference

    private BigDecimal interestRate;
    private String loanProductType;
    private BigDecimal loanServiceFees;
    private String payeeCif;
    private Integer installments;
    private BigDecimal loanAmount;
    private Long loanVersion;   // for optimistic concurrency

    private LoanAgreementStatus enumLoanAgreementStatus;

    private LoanCurrency loanCurrency;

    private LocalDateTime creationTimestamp = LocalDateTime.now();
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}