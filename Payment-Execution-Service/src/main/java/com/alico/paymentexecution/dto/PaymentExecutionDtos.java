package com.alico.paymentexecution.dto;

import com.alico.paymentexecution.domain.PaymentControlStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public final class PaymentExecutionDtos {

    private PaymentExecutionDtos() {
    }

    public record RepaymentExecutionRequest(
            @NotBlank String transactionReference,
            @NotBlank String loanAgreementUuid,
            @NotBlank String arrangementUuid,
            @NotBlank String accountId,
            @NotNull BigDecimal amount,
            @NotBlank String currency
    ) {
    }

    public record PaymentControlRecordResponse(
            String transactionReference,
            String loanAgreementUuid,
            String arrangementUuid,
            String accountId,
            BigDecimal amount,
            String currency,
            PaymentControlStatus status,
            String failureReason,
            Long version
    ) {
    }
}
