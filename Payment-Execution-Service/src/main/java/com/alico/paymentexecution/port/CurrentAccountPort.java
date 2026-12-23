package com.alico.paymentexecution.port;

import java.math.BigDecimal;

public interface CurrentAccountPort {
    void debitAccount(String accountId, String transactionReference, BigDecimal amount, String currency);

    void reverseAccountDebit(String originalTransactionReference);
}
