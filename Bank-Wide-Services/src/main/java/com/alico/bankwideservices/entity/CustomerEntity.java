package com.alico.bankwideservices.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.math.RoundingMode;

@Entity
@Table(name = "customers")
public class CustomerEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(max = 100)
    private String name;

    @NotBlank
    @Size(max = 100)
    private String surname;

    /** Maximum credit a customer may use (≥ 0). */
    @DecimalMin(value = "0.00")
    @Digits(integer = 15, fraction = 2)
    private BigDecimal creditLimit = BigDecimal.ZERO;

    /** Currently used part of the credit limit (≥ 0). */
    @DecimalMin(value = "0.00")
    @Digits(integer = 15, fraction = 2)
    private BigDecimal usedCreditLimit = BigDecimal.ZERO;

    // ----- Business helpers --------------------------------------------------

    @Transient
    public BigDecimal getAvailableCredit() {
        return creditLimit.subtract(usedCreditLimit)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
    }

    public void increaseUsedCredit(BigDecimal amount) {
        usedCreditLimit = usedCreditLimit.add(amount).setScale(2, RoundingMode.HALF_UP);
    }

    public void decreaseUsedCredit(BigDecimal amount) {
        usedCreditLimit = usedCreditLimit.subtract(amount).max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
    }

    // Getters and setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSurname() {
        return surname;
    }

    public void setSurname(String surname) {
        this.surname = surname;
    }

    public BigDecimal getCreditLimit() {
        return creditLimit;
    }

    public void setCreditLimit(BigDecimal creditLimit) {
        this.creditLimit = creditLimit;
    }

    public BigDecimal getUsedCreditLimit() {
        return usedCreditLimit;
    }

    public void setUsedCreditLimit(BigDecimal usedCreditLimit) {
        this.usedCreditLimit = usedCreditLimit;
    }
}