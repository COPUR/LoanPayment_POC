package com.loan.domain.service;

import com.loan.domain.entity.Customer;
import com.loan.domain.entity.Loan;
import com.loan.domain.entity.LoanInstallment;
import com.loan.domain.exception.DomainException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class LoanDomainServiceTest {

    private final LoanDomainService service = new LoanDomainService();

    private Customer sampleCustomer(BigDecimal limit) {
        return Customer.builder()
                .id(1L)
                .name("Ada")
                .surname("Lovelace")
                .creditLimit(limit)
                .usedCreditLimit(BigDecimal.ZERO)
                .build();
    }

    @Test
    void createLoanValidatesInputsAndGeneratesInstallments() {
        Customer customer = sampleCustomer(new BigDecimal("50000.00"));
        assertThrows(DomainException.class, () ->
                service.createLoan(customer, new BigDecimal("1000"), new BigDecimal("0.05"), 12, LocalDate.of(2026, 1, 15)));
        assertThrows(DomainException.class, () ->
                service.createLoan(customer, new BigDecimal("1000"), new BigDecimal("0.60"), 12, LocalDate.of(2026, 1, 15)));
        assertThrows(DomainException.class, () ->
                service.createLoan(customer, new BigDecimal("1000"), new BigDecimal("0.20"), 10, LocalDate.of(2026, 1, 15)));

        Loan loan = service.createLoan(customer, new BigDecimal("1000.00"), new BigDecimal("0.20"), 6, LocalDate.of(2026, 1, 15));
        assertEquals(new BigDecimal("1200.00"), loan.getLoanAmount());
        assertEquals(6, loan.getInstallments().size());
        assertEquals(LocalDate.of(2026, 2, 1), loan.getInstallments().get(0).getDueDate());
        assertEquals(new BigDecimal("1200.00"), customer.getUsedCreditLimit());
        assertFalse(loan.getIsPaid());

        Customer lowCredit = sampleCustomer(new BigDecimal("100.00"));
        assertThrows(DomainException.class, () ->
                service.createLoan(lowCredit, new BigDecimal("1000.00"), new BigDecimal("0.20"), 6, LocalDate.of(2026, 1, 15)));
    }

    @Test
    void processPaymentAppliesEarlyDiscountOnTimeAndLatePenaltyWithAdvanceCap() {
        Customer customer = sampleCustomer(new BigDecimal("50000.00"));
        Loan loan = service.createLoan(customer, new BigDecimal("1000.00"), new BigDecimal("0.20"), 6, LocalDate.of(2026, 1, 15));

        // Early payment (5 days before 2026-02-01 -> 2026-01-27): 200 - 200*0.001*5 = 199.00; cannot pay beyond 3 months ahead (May+)
        int paidEarly = service.processPayment(loan, new BigDecimal("2000.00"), LocalDate.of(2026, 1, 27));
        assertEquals(3, paidEarly); // Feb, Mar, Apr (May is >3 months ahead from Jan)
        assertEquals(new BigDecimal("199.00"), loan.getInstallments().get(0).getPaidAmount());
        assertFalse(loan.getIsPaid());

        // Insufficient amount for next unpaid (May due 2026-05-01, paid on exact due date -> requires 200.00)
        assertEquals(0, service.processPayment(loan, new BigDecimal("10.00"), LocalDate.of(2026, 5, 1)));

        // Exact due date for May, plus late penalty (10 days late on 2026-07-11 for remaining Jun & Jul)
        assertEquals(1, service.processPayment(loan, new BigDecimal("200.00"), LocalDate.of(2026, 5, 1)));
        int paidLate = service.processPayment(loan, new BigDecimal("1000.00"), LocalDate.of(2026, 7, 11));
        assertEquals(2, paidLate);
        assertTrue(loan.getIsPaid());
        assertTrue(loan.getInstallments().stream().allMatch(LoanInstallment::getIsPaid));
    }
}
