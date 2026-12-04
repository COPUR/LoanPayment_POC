package com.alico.loanservice.dto;

import com.alico.loanservice.entity.LoanAgreement;
import com.alico.loanservice.entity.LoanExecution;
import com.fasterxml.classmate.AnnotationOverrides;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Builder
@AllArgsConstructor
@Getter
public class LoanResponseDto {

    @NotNull
    private Long loanVersion;

    private String agreementUUID;
    private BigDecimal interestRate;
    private String loanProductType;
    private BigDecimal loanServiceFees;
    private BigDecimal loanAmount;
    private Integer installments;
    private LocalDateTime createdAt;
    @Nullable
    private LoanAgreementDto loanAgreementDto;
    @Nullable
    private LoanExecutionDto loanExecutionDto;

    public LoanResponseDto(LoanAgreement loanAgreementEntity , LoanExecution loanExecutionEntity) {
        this.agreementUUID = loanAgreementEntity.getAgreementUUID();
        this.interestRate = loanAgreementEntity.getInterestRate();
        this.loanProductType = loanAgreementEntity.getLoanProductType();
        this.loanServiceFees = loanAgreementEntity.getLoanServiceFees();
        this.loanAmount = loanAgreementEntity.getLoanAmount();
        this.installments = loanAgreementEntity.getInstallments();
        this.createdAt = loanAgreementEntity.getCreationTimestamp();
        this.loanAgreementDto = LoanAgreementDto.builder()
                .agreementUUID(loanAgreementEntity.getAgreementUUID())
                .interestRate(loanAgreementEntity.getInterestRate())
                .loanProductType(loanAgreementEntity.getLoanProductType())
                .loanServiceFees(loanAgreementEntity.getLoanServiceFees())
                .payeeCif(loanAgreementEntity.getPayeeCif())
                .installments(loanAgreementEntity.getInstallments())
                .loanAmount(loanAgreementEntity.getLoanAmount())
                .enumLoanAgreementStatus(loanAgreementEntity.getEnumLoanAgreementStatus())
                .loanCurrency(loanAgreementEntity.getLoanCurrency())
                .loanVersion(loanAgreementEntity.getLoanVersion())
                .build();
        this.loanExecutionDto = LoanExecutionDto.builder()
                .executionUUID(loanExecutionEntity.getExecutionUUID())
                .enumLoanExecutionStatus(loanExecutionEntity.getEnumLoanExecutionStatus())
                .loanExecutionVersion(loanExecutionEntity.getLoanExecutionVersion())
                .disbursementDate(loanExecutionEntity.getDisbursementDate().toString())
                .agreementUUID(loanExecutionEntity.getAgreementUUID())
                .build();
    }


}