package com.loan.domain.entity;

import com.loan.domain.exception.DomainException;
import lombok.Builder;
import lombok.Getter;
import java.math.BigDecimal;

@Getter
@Builder
public class Customer {
    private Long id;
    private String name;
    private String surname;
    private BigDecimal creditLimit;
    private BigDecimal usedCreditLimit;

    public boolean hasSufficientCreditLimit(BigDecimal requiredAmount) {
        return creditLimit.subtract(usedCreditLimit).compareTo(requiredAmount) >= 0;
    }

    public void useCredit(BigDecimal amount) {
        if (!hasSufficientCreditLimit(amount)) {
            throw new DomainException("Customer does not have sufficient credit limit");
        }
        this.usedCreditLimit = this.usedCreditLimit.add(amount);
    }
}
