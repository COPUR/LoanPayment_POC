package com.alico.loanpaymentservice.domain.port.out;

import com.alico.loanpaymentservice.domain.model.LoanPaymentArrangement;

public interface LoanPaymentArrangementRepositoryPort {
    LoanPaymentArrangement save(LoanPaymentArrangement domain);
    java.util.Optional<LoanPaymentArrangement> findById(Long id);
    void deleteById(Long id);
}
