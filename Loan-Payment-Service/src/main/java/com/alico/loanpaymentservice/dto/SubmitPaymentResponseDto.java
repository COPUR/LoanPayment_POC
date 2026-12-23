package com.alico.loanpaymentservice.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Builder
public class SubmitPaymentResponseDto {
    private String transactionId;
    private String arrangementUUID;
    private BigDecimal finalPaidAmount;
    private BigDecimal appliedAmount;
    private BigDecimal unappliedSuspenseAmount;
    private BigDecimal discount;
    private BigDecimal penalty;
    private LocalDateTime paymentDate;
    private BigDecimal updatedRemainingAmount;
    private Long updatedArrangementVersion;
}