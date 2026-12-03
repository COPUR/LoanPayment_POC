package com.alico.loanservice.domain.model;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.validator.constraints.UUID;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class LoanAgreement {

    @UUID
        private Long id;

        private String agreementUUID; // for idempotency or external reference

    private BigDecimal interestRate;
    private String loanProductType;
    private BigDecimal loanServiceFees;
    private String payeeCif;
    private Integer installments;
    private BigDecimal loanAmount;
    @Version
    private Long loanVersion;   // for optimistic concurrency




    @Enumerated(EnumType.STRING)
    private LoanAgreementStatus enumLoanAgreementStatus;

    @Enumerated(EnumType.STRING)
    private LoanCurrency loanCurrency;

        private LocalDateTime creationTimestamp = LocalDateTime.now();
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;


}