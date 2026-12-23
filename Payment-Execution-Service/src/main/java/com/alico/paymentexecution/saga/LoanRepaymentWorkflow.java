package com.alico.paymentexecution.saga;

import com.alico.paymentexecution.dto.PaymentExecutionDtos.PaymentControlRecordResponse;
import com.alico.paymentexecution.dto.PaymentExecutionDtos.RepaymentExecutionRequest;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface LoanRepaymentWorkflow {

    @WorkflowMethod
    PaymentControlRecordResponse executeRepayment(RepaymentExecutionRequest request);
}
