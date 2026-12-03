package com.loan.domain.entity;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Builder
public class LoanInstallment {
    private Long id;
    private Long loanId;
    private BigDecimal amount;
    @Setter
    private BigDecimal paidAmount;
    private LocalDate dueDate;
    @Setter
    private LocalDate paymentDate;
    @Setter
    private Boolean isPaid;

    public void pay(BigDecimal amount, LocalDate paymentDate) {
        this.paidAmount = amount;
        this.paymentDate = paymentDate;
        this.isPaid = true;
    }
}
