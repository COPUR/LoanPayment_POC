package com.alico.loanservice.domain.port.out;

import com.alico.loanservice.domain.model.LoanAgreement;

public interface LoanAgreementRepositoryPort {
    LoanAgreement save(LoanAgreement domain);
    java.util.Optional<LoanAgreement> findById(Long id);
    void deleteById(Long id);
}
