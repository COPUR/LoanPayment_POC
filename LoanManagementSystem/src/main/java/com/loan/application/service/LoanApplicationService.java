package com.loan.application.service;

import com.loan.application.port.in.LoanUseCase;
import com.loan.application.port.out.CustomerPort;
import com.loan.application.port.out.LoanPort;
import com.loan.domain.entity.Customer;
import com.loan.domain.entity.Loan;
import com.loan.domain.entity.LoanInstallment;
import com.loan.domain.exception.DomainException;
import com.loan.domain.service.LoanDomainService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LoanApplicationService implements LoanUseCase {

    private final CustomerPort customerPort;
    private final LoanPort loanPort;
    private final LoanDomainService loanDomainService;

    @Override
    @Transactional
    public Loan createLoan(Long customerId, BigDecimal amount, BigDecimal interestRate, int numberOfInstallments) {
        Customer customer = customerPort.findById(customerId)
                .orElseThrow(() -> new DomainException("Customer not found"));

        Loan loan = loanDomainService.createLoan(customer, amount, interestRate, numberOfInstallments, LocalDate.now());
        
        customerPort.save(customer);
        return loanPort.save(loan);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Loan> listLoans(Long customerId, Integer numberOfInstallments, Boolean isPaid) {
        return loanPort.findByCustomerId(customerId, numberOfInstallments, isPaid);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LoanInstallment> listInstallments(Long loanId) {
        Loan loan = loanPort.findById(loanId)
                .orElseThrow(() -> new DomainException("Loan not found"));
        return loan.getInstallments();
    }

    @Override
    @Transactional
    public void payLoan(Long loanId, BigDecimal amount) {
        Loan loan = loanPort.findById(loanId)
                .orElseThrow(() -> new DomainException("Loan not found"));

        int installmentsPaid = loanDomainService.processPayment(loan, amount, LocalDate.now());
        
        if (installmentsPaid > 0) {
            loanPort.save(loan);
        } else {
            throw new DomainException("Payment amount is insufficient or conditions not met");
        }
    }
}
