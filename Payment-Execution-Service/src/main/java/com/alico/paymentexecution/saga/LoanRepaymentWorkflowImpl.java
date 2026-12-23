package com.alico.paymentexecution.saga;

import com.alico.paymentexecution.dto.PaymentExecutionDtos.PaymentControlRecordResponse;
import com.alico.paymentexecution.dto.PaymentExecutionDtos.RepaymentExecutionRequest;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.workflow.Saga;
import io.temporal.workflow.Workflow;

import java.time.Duration;

/**
 * Temporal repayment saga running in namespace fam-lend.enhanced-loan-management.
 * Holds NO open database transactions; each activity executes inside its owning BIAN domain.
 */
public class LoanRepaymentWorkflowImpl implements LoanRepaymentWorkflow {

    private final LoanRepaymentActivities activities = Workflow.newActivityStub(
            LoanRepaymentActivities.class,
            ActivityOptions.newBuilder()
                    .setStartToCloseTimeout(Duration.ofSeconds(30))
                    .setRetryOptions(RetryOptions.newBuilder().setMaximumAttempts(1).build())
                    .build());

    @Override
    public PaymentControlRecordResponse executeRepayment(RepaymentExecutionRequest request) {
        Saga saga = new Saga(new Saga.Options.Builder().setParallelCompensation(false).build());
        activities.initiateControlRecord(request);

        try {
            activities.debitCurrentAccount(request);
            saga.addCompensation(activities::compensateAccountDebit, request, "Loan repayment booking failed");
            activities.bookLoanRepayment(request);
            return activities.settleControlRecord(request.transactionReference());
        } catch (ActivityFailure ex) {
            saga.compensate();
            throw ex;
        }
    }
}
