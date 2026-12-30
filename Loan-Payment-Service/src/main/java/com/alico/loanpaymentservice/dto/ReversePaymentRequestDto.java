package com.alico.loanpaymentservice.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ReversePaymentRequestDto {
    private String originalIdempotencyKey;
    private String reason;
}
