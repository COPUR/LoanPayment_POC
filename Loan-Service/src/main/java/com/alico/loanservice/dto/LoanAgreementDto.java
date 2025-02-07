package com.alico.loanservice.dto;

import com.alico.loanservice.entity.LoanAgreementStatus;
import com.alico.loanservice.entity.LoanCurrency;
import com.alico.loanservice.validation.ValidInstallments;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@Builder
public class LoanAgreementDto {
    @NotNull(message = "agreementUUID cannot be null")
    private String agreementUUID;    // optional: if provided, used for idempotency

    @NotNull(message = "interestRate cannot be null")
    private BigDecimal interestRate;

    @NotNull(message = "loanProductType cannot be null")
    private String loanProductType;

    @NotNull(message = "loanServiceFees cannot be null")
    private BigDecimal loanServiceFees;

    @NotNull(message = "payeeCif cannot be null")
    private String payeeCif;

    @NotNull(message = "Installments cannot be null")
    @ValidInstallments
    private Integer installments;

    @NotNull(message = "loanAmount cannot be null")
    private BigDecimal loanAmount;

    @NotNull(message = "enumLoanAgreementStatus cannot be null")
    private LoanAgreementStatus enumLoanAgreementStatus;

    @NotNull(message = "loanCurrency cannot be null")
    private LoanCurrency loanCurrency;

    @NotNull(message = "version cannot be null")
    private Long loanVersion;
    @NotNull(message = "creationTimestamp cannot be null")
    private LocalDateTime createdAt;

}