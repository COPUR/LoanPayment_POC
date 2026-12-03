package com.loan.application.port.out;

import com.loan.domain.entity.Loan;
import java.util.List;
import java.util.Optional;

public interface LoanPort {
    Loan save(Loan loan);
    Optional<Loan> findById(Long id);
    List<Loan> findByCustomerId(Long customerId, Integer numberOfInstallments, Boolean isPaid);
}
