package com.alico.loanpaymentservice.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class PaymentIdempotencyConflictException extends RuntimeException {
    public PaymentIdempotencyConflictException(String message) {
        super(message);
    }
}
