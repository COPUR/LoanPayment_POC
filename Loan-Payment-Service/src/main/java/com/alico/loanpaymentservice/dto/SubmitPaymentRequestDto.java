package com.alico.loanpaymentservice.dto;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
public class SubmitPaymentRequestDto {
    private String arrangementUUID;
    private LocalDateTime paymentDate;
    private BigDecimal payAmount;
    private Long arrangementVersion;  // optional concurrency check
}