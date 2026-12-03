package com.alico.loanservice.dto;

import com.alico.loanservice.entity.LoanAgreementStatus;
import com.alico.loanservice.entity.LoanExecutionStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class LoanUpdateRequestDto {
    @NotNull
    private Long loanVersion;  // concurrency check

    // Fields you allow updating
    private BigDecimal interestRate;
    private BigDecimal loanServiceFees;
    private BigDecimal monetaryAmount;
    private Integer installments;
    private LoanAgreementStatus enumLoanAgreementStatus;
    private LoanExecutionStatus enumLoanExecutionStatus;
    
    // Optional fields for updating 'execution' or 'redistribution'
    private String installmentAmountList;
    private String installmentDateList;
    private String redistributionType;
    private String redistributionDetails;
}