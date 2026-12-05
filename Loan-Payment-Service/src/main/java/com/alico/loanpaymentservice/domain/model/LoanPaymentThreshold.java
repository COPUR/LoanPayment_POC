package com.alico.loanpaymentservice.domain.model;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class LoanPaymentThreshold {
    private Long id;

    private String thresholdKey;
    private String thresholdValue;
    private Long tresholdVersion;
    private String product_code;
    private String description;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

