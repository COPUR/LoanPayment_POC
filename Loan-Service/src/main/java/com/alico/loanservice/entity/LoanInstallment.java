package com.alico.loanservice.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "loan_installments")
@Getter
@Setter
public class LoanInstallment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agreement_uuid", nullable = false)
    private String agreementUUID;

    @Column(name = "installment_number", nullable = false)
    private Integer installmentNumber;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "fee_due", nullable = false, precision = 19, scale = 2)
    private BigDecimal feeDue = BigDecimal.ZERO;

    @Column(name = "interest_due", nullable = false, precision = 19, scale = 2)
    private BigDecimal interestDue = BigDecimal.ZERO;

    @Column(name = "principal_due", nullable = false, precision = 19, scale = 2)
    private BigDecimal principalDue = BigDecimal.ZERO;

    @Column(name = "fee_paid", nullable = false, precision = 19, scale = 2)
    private BigDecimal feePaid = BigDecimal.ZERO;

    @Column(name = "interest_paid", nullable = false, precision = 19, scale = 2)
    private BigDecimal interestPaid = BigDecimal.ZERO;

    @Column(name = "principal_paid", nullable = false, precision = 19, scale = 2)
    private BigDecimal principalPaid = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private InstallmentStatus status = InstallmentStatus.SCHEDULED;

    @Column(name = "late_fee_assessed", nullable = false)
    private boolean lateFeeAssessed = false;

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    public BigDecimal remainingFee() {
        return feeDue.subtract(feePaid).max(BigDecimal.ZERO);
    }

    public BigDecimal remainingInterest() {
        return interestDue.subtract(interestPaid).max(BigDecimal.ZERO);
    }

    public BigDecimal remainingPrincipal() {
        return principalDue.subtract(principalPaid).max(BigDecimal.ZERO);
    }

    public boolean isFullyPaid() {
        return remainingFee().signum() == 0
                && remainingInterest().signum() == 0
                && remainingPrincipal().signum() == 0;
    }
}
