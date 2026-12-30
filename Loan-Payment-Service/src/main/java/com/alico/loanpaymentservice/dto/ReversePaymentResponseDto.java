package com.alico.loanpaymentservice.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@Builder
public class ReversePaymentResponseDto {
    private String originalIdempotencyKey;
    private String reversalReference;
    private String arrangementUUID;
    private BigDecimal reversedAmount;
    private BigDecimal updatedRemainingAmount;
    private boolean replayed;
}
