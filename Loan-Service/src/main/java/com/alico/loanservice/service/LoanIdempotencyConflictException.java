package com.alico.loanservice.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class LoanIdempotencyConflictException extends RuntimeException {
    public LoanIdempotencyConflictException(String message) {
        super(message);
    }
}
