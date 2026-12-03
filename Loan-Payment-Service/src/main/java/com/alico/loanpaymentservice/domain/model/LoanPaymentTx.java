package com.alico.loanpaymentservice.domain.model;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
public class LoanPaymentTx {

        private Long id;

    // Many PaymentTx can link to one arrangement
            private LoanPaymentArrangement arrangement;

    private BigDecimal payAmount;
    private BigDecimal discount;
    private BigDecimal penalty;
    private BigDecimal finalPaidAmount;

    private LocalDateTime paymentDate;
    private LocalDateTime createdAt;

    void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}