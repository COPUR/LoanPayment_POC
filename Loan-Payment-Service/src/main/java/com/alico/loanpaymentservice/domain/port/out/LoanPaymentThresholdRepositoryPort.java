package com.alico.loanpaymentservice.domain.port.out;

import com.alico.loanpaymentservice.domain.model.LoanPaymentThreshold;

public interface LoanPaymentThresholdRepositoryPort {
    LoanPaymentThreshold save(LoanPaymentThreshold domain);
    java.util.Optional<LoanPaymentThreshold> findById(Long id);
    void deleteById(Long id);
}
