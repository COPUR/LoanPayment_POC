package com.alico.paymentexecution.service;

import com.alico.paymentexecution.dto.PaymentExecutionDtos.CompensationAuditResponse;
import com.alico.paymentexecution.dto.PaymentExecutionDtos.PaymentControlRecordResponse;
import com.alico.paymentexecution.dto.PaymentExecutionDtos.RepaymentExecutionRequest;
import com.alico.paymentexecution.saga.LoanRepaymentActivities;
import org.springframework.stereotype.Service;

/**
 * Local orchestration service coordinating separate domain transactions when running outside an external Temporal cluster.
 */
@Service
public class PaymentExecutionCoordinator {

    private final LoanRepaymentActivities activities;
    private final PaymentControlRecordService controlRecordService;

    public PaymentExecutionCoordinator(
            LoanRepaymentActivities activities,
            PaymentControlRecordService controlRecordService) {
        this.activities = activities;
        this.controlRecordService = controlRecordService;
    }

    public PaymentControlRecordResponse executeRepayment(RepaymentExecutionRequest request) {
        activities.initiateControlRecord(request);
        activities.debitCurrentAccount(request);
        try {
            activities.bookLoanRepayment(request);
        } catch (RuntimeException ex) {
            activities.compensateAccountDebit(request, ex.getMessage());
            throw ex;
        }
        return activities.settleControlRecord(request.transactionReference());
    }

    public PaymentControlRecordResponse getControlRecord(String transactionReference) {
        return controlRecordService.getByTransactionReference(transactionReference);
    }

    public CompensationAuditResponse getCompensationAudit(String transactionReference) {
        return controlRecordService.getCompensationAudit(transactionReference);
    }
}
