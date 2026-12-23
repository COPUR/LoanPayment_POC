package com.alico.paymentexecution.saga;

import com.alico.paymentexecution.dto.PaymentExecutionDtos.PaymentControlRecordResponse;
import com.alico.paymentexecution.dto.PaymentExecutionDtos.RepaymentExecutionRequest;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

@ActivityInterface
public interface LoanRepaymentActivities {

    @ActivityMethod
    PaymentControlRecordResponse initiateControlRecord(RepaymentExecutionRequest request);

    @ActivityMethod
    PaymentControlRecordResponse debitCurrentAccount(RepaymentExecutionRequest request);

    @ActivityMethod
    PaymentControlRecordResponse bookLoanRepayment(RepaymentExecutionRequest request);

    @ActivityMethod
    PaymentControlRecordResponse settleControlRecord(String transactionReference);

    @ActivityMethod
    PaymentControlRecordResponse compensateAccountDebit(RepaymentExecutionRequest request, String reason);
}
