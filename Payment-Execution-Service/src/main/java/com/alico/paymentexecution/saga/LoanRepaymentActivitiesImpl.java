package com.alico.paymentexecution.saga;

import com.alico.paymentexecution.dto.PaymentExecutionDtos.PaymentControlRecordResponse;
import com.alico.paymentexecution.dto.PaymentExecutionDtos.RepaymentExecutionRequest;
import com.alico.paymentexecution.port.ConsumerLoanPort;
import com.alico.paymentexecution.port.CurrentAccountPort;
import com.alico.paymentexecution.service.PaymentControlRecordService;
import io.temporal.failure.ApplicationFailure;
import org.springframework.stereotype.Component;

@Component
public class LoanRepaymentActivitiesImpl implements LoanRepaymentActivities {

    private final PaymentControlRecordService controlRecordService;
    private final CurrentAccountPort currentAccountPort;
    private final ConsumerLoanPort consumerLoanPort;

    public LoanRepaymentActivitiesImpl(
            PaymentControlRecordService controlRecordService,
            CurrentAccountPort currentAccountPort,
            ConsumerLoanPort consumerLoanPort) {
        this.controlRecordService = controlRecordService;
        this.currentAccountPort = currentAccountPort;
        this.consumerLoanPort = consumerLoanPort;
    }

    @Override
    public PaymentControlRecordResponse initiateControlRecord(RepaymentExecutionRequest request) {
        return controlRecordService.initiate(request);
    }

    @Override
    public PaymentControlRecordResponse debitCurrentAccount(RepaymentExecutionRequest request) {
        try {
            currentAccountPort.debitAccount(
                    request.accountId(),
                    request.transactionReference(),
                    request.amount(),
                    request.currency());
        } catch (RuntimeException ex) {
            controlRecordService.markRejected(request.transactionReference(), ex.getMessage());
            throw ApplicationFailure.newNonRetryableFailure(ex.getMessage(), "CURRENT_ACCOUNT_REJECTED");
        }
        return controlRecordService.markDebited(request.transactionReference());
    }

    @Override
    public PaymentControlRecordResponse bookLoanRepayment(RepaymentExecutionRequest request) {
        try {
            consumerLoanPort.applyRepayment(
                    request.transactionReference(),
                    request.loanAgreementUuid(),
                    request.arrangementUuid(),
                    request.amount());
        } catch (RuntimeException ex) {
            throw ApplicationFailure.newNonRetryableFailure(ex.getMessage(), "LOAN_BOOKING_FAILED");
        }
        return controlRecordService.markBooked(request.transactionReference());
    }

    @Override
    public PaymentControlRecordResponse settleControlRecord(String transactionReference) {
        return controlRecordService.markSettled(transactionReference);
    }

    @Override
    public PaymentControlRecordResponse compensateAccountDebit(RepaymentExecutionRequest request, String reason) {
        currentAccountPort.reverseAccountDebit(request.transactionReference());
        return controlRecordService.markReversed(request.transactionReference(), reason);
    }
}
