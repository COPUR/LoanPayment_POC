package com.alico.loanservice.domain.port.out;

import com.alico.loanservice.domain.model.LoanProduct;

public interface LoanProductRepositoryPort {
    LoanProduct save(LoanProduct domain);
    java.util.Optional<LoanProduct> findById(Long id);
    void deleteById(Long id);
}
