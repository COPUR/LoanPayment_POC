package com.alico.paymentexecution.port;

import java.math.BigDecimal;

public interface ConsumerLoanPort {
    void applyRepayment(String transactionReference, String loanAgreementUuid, String arrangementUuid, BigDecimal amount);
}
