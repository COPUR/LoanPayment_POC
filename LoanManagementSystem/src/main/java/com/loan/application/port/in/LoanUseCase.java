package com.loan.application.port.in;

import com.loan.domain.entity.Loan;
import com.loan.domain.entity.LoanInstallment;
import java.math.BigDecimal;
import java.util.List;

public interface LoanUseCase {
    Loan createLoan(Long customerId, BigDecimal amount, BigDecimal interestRate, int numberOfInstallments);
    List<Loan> listLoans(Long customerId, Integer numberOfInstallments, Boolean isPaid);
    List<LoanInstallment> listInstallments(Long loanId);
    void payLoan(Long loanId, BigDecimal amount);
}
