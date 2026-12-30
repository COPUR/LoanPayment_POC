package com.alico.loanpaymentservice.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Builder
public class LoanPaymentArrangementDto {
    private String arrangementUUID;
    private String loanAgreementUUID;
    private BigDecimal totalAmount;
    private BigDecimal remainingAmount;
    private BigDecimal paidAmount;
    private BigDecimal unappliedSuspenseAmount;
    private String currency;
    private Integer installmentSize;
    private LocalDateTime expectedPaymentDate;
    private Long arrangementVersion;  // concurrency version
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}