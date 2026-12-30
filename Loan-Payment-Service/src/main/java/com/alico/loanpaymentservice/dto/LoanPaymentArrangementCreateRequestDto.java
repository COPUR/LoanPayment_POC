package com.alico.loanpaymentservice.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.math.BigDecimal;

@Getter
@Setter
public class LoanPaymentArrangementCreateRequestDto {
    private String arrangementUUID;    // optional, for idempotency
    private String loanAgreementUUID;  // which loan
    private BigDecimal totalAmount;
    private Integer installmentSize;
    private LocalDateTime expectedPaymentDate;
    private String currency;
}