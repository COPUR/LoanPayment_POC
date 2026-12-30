package com.alico.loanservice.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public final class LoanServicingDtos {

    private LoanServicingDtos() {
    }

    public record DisbursementRequest(
            String transactionReference,
            String settlementAccountId,
            LocalDate disbursementDate,
            LocalDate firstDueDate
    ) {
    }

    public record DisbursementResponse(
            String agreementUUID,
            String lifecycleStatus,
            BigDecimal disbursedAmount,
            BigDecimal outstandingPrincipal,
            String currency,
            int installmentCount,
            String outboxEventType,
            boolean replayed
    ) {
    }

    public record InstallmentResponse(
            Integer installmentNumber,
            LocalDate dueDate,
            BigDecimal feeDue,
            BigDecimal interestDue,
            BigDecimal principalDue,
            BigDecimal feePaid,
            BigDecimal interestPaid,
            BigDecimal principalPaid,
            String status,
            boolean lateFeeAssessed
    ) {
    }

    public record FeeAssessmentRequest(
            Integer installmentNumber,
            BigDecimal feeAmount,
            String reason
    ) {
    }

    public record RepaymentRequest(
            String transactionReference,
            BigDecimal amount,
            String currency,
            LocalDate paymentDate,
            Integer installmentNumber
    ) {
    }

    public record RepaymentResponse(
            String transactionReference,
            String agreementUUID,
            String currency,
            BigDecimal feeAllocated,
            BigDecimal interestAllocated,
            BigDecimal principalAllocated,
            BigDecimal suspenseAllocated,
            String installmentStatus,
            BigDecimal outstandingPrincipal,
            String delinquencyStatus,
            int daysPastDue,
            BigDecimal lateFeeCharged,
            boolean replayed
    ) {
    }

    public record ReversalRequest(
            LocalDate businessDate,
            String reason
    ) {
    }

    public record ReversalResponse(
            String originalTransactionReference,
            String reversalReference,
            String installmentStatus,
            BigDecimal restoredPrincipal,
            BigDecimal outstandingPrincipal,
            boolean replayed
    ) {
    }

    public record EodDateRequest(
            LocalDate businessDate
    ) {
    }

    public record AccrualResponse(
            String agreementUUID,
            LocalDate businessDate,
            BigDecimal dailyAccruedAmount,
            BigDecimal totalAccruedInterest,
            String dayCountConvention,
            boolean replayed
    ) {
    }

    public record DelinquencyEodResponse(
            String agreementUUID,
            LocalDate businessDate,
            String delinquencyStatus,
            int daysPastDue,
            BigDecimal lateFeeAssessedNow,
            BigDecimal totalLateFeesDue,
            boolean overdueNotificationEmitted
    ) {
    }
}
