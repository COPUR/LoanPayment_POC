package com.alico.loanpaymentservice.domain.port.out;

import com.alico.loanpaymentservice.domain.model.LoanPaymentTx;

public interface LoanPaymentTxRepositoryPort {
    LoanPaymentTx save(LoanPaymentTx domain);
    java.util.Optional<LoanPaymentTx> findById(Long id);
    void deleteById(Long id);
}
