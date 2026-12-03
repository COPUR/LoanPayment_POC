package com.loan.domain.entity;

import lombok.Builder;
import lombok.Getter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Getter
@Builder
public class Loan {
    private Long id;
    private Long customerId;
    private BigDecimal loanAmount; 
    private Integer numberOfInstallment;
    private LocalDate createDate;
    private Boolean isPaid;
    private List<LoanInstallment> installments;

    public void markAsPaid() {
        this.isPaid = true;
    }
}
