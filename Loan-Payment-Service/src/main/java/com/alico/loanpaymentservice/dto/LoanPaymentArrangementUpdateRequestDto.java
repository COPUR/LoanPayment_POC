package com.alico.loanpaymentservice.dto;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
public class LoanPaymentArrangementUpdateRequestDto {
    private BigDecimal totalAmount;
    private LocalDateTime expectedPaymentDate;
    private Integer installmentSize;
    private Long arrangementVersion; // concurrency check
}