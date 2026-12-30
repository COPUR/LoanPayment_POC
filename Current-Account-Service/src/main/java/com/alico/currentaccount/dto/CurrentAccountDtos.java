package com.alico.currentaccount.dto;

import com.alico.currentaccount.domain.AccountStatus;
import com.alico.currentaccount.domain.PostingDirection;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

public final class CurrentAccountDtos {

    private CurrentAccountDtos() {
    }

    public record CreateAccountRequest(
            @NotBlank String accountId,
            @NotBlank String customerId,
            @NotBlank String currency,
            @NotNull BigDecimal initialBalance
    ) {
    }

    public record AccountResponse(
            String accountId,
            String customerId,
            String currency,
            BigDecimal balance,
            AccountStatus status,
            Long version
    ) {
    }

    public record DebitRequest(
            @NotBlank String accountId,
            @NotBlank String transactionReference,
            @NotNull BigDecimal amount,
            @NotBlank String currency
    ) {
    }

    public record CreditRequest(
            @NotBlank String accountId,
            @NotBlank String transactionReference,
            @NotNull BigDecimal amount,
            @NotBlank String currency
    ) {
    }

    public record ReversalRequest(
            @NotBlank String originalTransactionReference
    ) {
    }

    public record TransferRequest(
            @NotBlank String fromAccountId,
            @NotBlank String toAccountId,
            @NotBlank String transactionReference,
            @NotNull BigDecimal amount,
            @NotBlank String currency
    ) {
    }

    public record AccountPostingResponse(
            String transactionReference,
            String accountId,
            PostingDirection direction,
            BigDecimal amount,
            String currency,
            BigDecimal balanceAfter,
            boolean replayed
    ) {
    }

    public record TransferResponse(
            String transactionReference,
            List<String> lockAcquisitionOrder,
            BigDecimal fromBalanceAfter,
            BigDecimal toBalanceAfter
    ) {
    }
}
