package com.alico.loanservice.dto;

import com.alico.loanservice.entity.LoanAgreement;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
@Getter
public class LoanResponseDto {
    private String agreementUUID;
    private BigDecimal interestRate;
    private String loanProductType;
    private BigDecimal loanServiceFees;
    private BigDecimal monetaryAmount;
    private Integer installments;
    private LocalDateTime createdAt;

    public LoanResponseDto(LoanAgreement entity) {
        this.agreementUUID = entity.getAgreementUUID();
        this.interestRate = entity.getInterestRate();
        this.loanProductType = entity.getLoanProductType();
        this.loanServiceFees = entity.getLoanServiceFees();
        this.monetaryAmount = entity.getMonetaryAmount();
        this.installments = entity.getInstallments();
        this.createdAt = entity.getCreationTimestamp();
    }
    

}