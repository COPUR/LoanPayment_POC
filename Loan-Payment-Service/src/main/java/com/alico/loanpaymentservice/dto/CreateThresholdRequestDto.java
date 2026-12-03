package com.alico.loanpaymentservice.dto;

import lombok.Data;

@Data
public class CreateThresholdRequestDto {
    private String thresholdKey;
    private String productCode;
    private String thresholdValue;
    private Long tresholdVersion;  // can be optional, default 1
    private String description;
}