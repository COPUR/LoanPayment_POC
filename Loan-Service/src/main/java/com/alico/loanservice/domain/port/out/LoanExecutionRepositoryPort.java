package com.alico.loanservice.domain.port.out;

import com.alico.loanservice.domain.model.LoanExecution;

public interface LoanExecutionRepositoryPort {
    LoanExecution save(LoanExecution domain);
    java.util.Optional<LoanExecution> findById(Long id);
    void deleteById(Long id);
}
