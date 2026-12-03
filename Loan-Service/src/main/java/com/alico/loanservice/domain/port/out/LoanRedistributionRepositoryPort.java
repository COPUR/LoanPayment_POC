package com.alico.loanservice.domain.port.out;

import com.alico.loanservice.domain.model.LoanRedistribution;

public interface LoanRedistributionRepositoryPort {
    LoanRedistribution save(LoanRedistribution domain);
    java.util.Optional<LoanRedistribution> findById(Long id);
    void deleteById(Long id);
}
