package com.loan.domain.service;

import com.loan.domain.entity.Customer;
import com.loan.domain.entity.Loan;
import com.loan.domain.entity.LoanInstallment;
import com.loan.domain.exception.DomainException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class LoanDomainService {

    public Loan createLoan(Customer customer, BigDecimal principal, BigDecimal interestRate, int numberOfInstallments, LocalDate createDate) {
        if (interestRate.compareTo(new BigDecimal("0.1")) < 0 || interestRate.compareTo(new BigDecimal("0.5")) > 0) {
            throw new DomainException("Interest rate must be between 0.1 and 0.5");
        }
        if (numberOfInstallments != 6 && numberOfInstallments != 9 && numberOfInstallments != 12 && numberOfInstallments != 24) {
            throw new DomainException("Number of installments must be 6, 9, 12, or 24");
        }

        BigDecimal totalAmount = principal.multiply(BigDecimal.ONE.add(interestRate)).setScale(2, RoundingMode.HALF_UP);
        customer.useCredit(totalAmount);

        BigDecimal installmentAmount = totalAmount.divide(BigDecimal.valueOf(numberOfInstallments), 2, RoundingMode.HALF_UP);

        List<LoanInstallment> installments = new ArrayList<>();
        LocalDate dueDate = createDate.plusMonths(1).withDayOfMonth(1);
        for (int i = 0; i < numberOfInstallments; i++) {
            installments.add(LoanInstallment.builder()
                    .amount(installmentAmount)
                    .paidAmount(BigDecimal.ZERO)
                    .dueDate(dueDate.plusMonths(i))
                    .isPaid(false)
                    .build());
        }

        return Loan.builder()
                .customerId(customer.getId())
                .loanAmount(totalAmount)
                .numberOfInstallment(numberOfInstallments)
                .createDate(createDate)
                .isPaid(false)
                .installments(installments)
                .build();
    }

    public int processPayment(Loan loan, BigDecimal paymentAmount, LocalDate paymentDate) {
        List<LoanInstallment> unpaidInstallments = loan.getInstallments().stream()
                .filter(i -> !i.getIsPaid())
                .sorted((i1, i2) -> i1.getDueDate().compareTo(i2.getDueDate()))
                .collect(Collectors.toList());

        BigDecimal remainingAmount = paymentAmount;
        int installmentsPaid = 0;

        for (LoanInstallment installment : unpaidInstallments) {
            if (ChronoUnit.MONTHS.between(paymentDate.withDayOfMonth(1), installment.getDueDate().withDayOfMonth(1)) > 3) {
                break; // Maximum 3 months advance payment
            }

            BigDecimal requiredAmount = calculateRequiredAmount(installment, paymentDate);

            if (remainingAmount.compareTo(requiredAmount) >= 0) {
                installment.pay(requiredAmount, paymentDate);
                remainingAmount = remainingAmount.subtract(requiredAmount);
                installmentsPaid++;
            } else {
                break; // Installments must be paid in full
            }
        }

        if (loan.getInstallments().stream().allMatch(LoanInstallment::getIsPaid)) {
            loan.markAsPaid();
        }

        return installmentsPaid;
    }

    private BigDecimal calculateRequiredAmount(LoanInstallment installment, LocalDate paymentDate) {
        long daysDifference = ChronoUnit.DAYS.between(paymentDate, installment.getDueDate());
        BigDecimal penaltyOrDiscount = installment.getAmount()
                .multiply(new BigDecimal("0.001"))
                .multiply(BigDecimal.valueOf(Math.abs(daysDifference)))
                .setScale(2, RoundingMode.HALF_UP);

        if (daysDifference > 0) {
            // Early payment discount
            return installment.getAmount().subtract(penaltyOrDiscount);
        } else if (daysDifference < 0) {
            // Late payment penalty
            return installment.getAmount().add(penaltyOrDiscount);
        } else {
            return installment.getAmount();
        }
    }
}
