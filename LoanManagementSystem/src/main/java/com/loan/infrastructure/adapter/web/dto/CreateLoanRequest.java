package com.loan.infrastructure.adapter.web.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class CreateLoanRequest {
    @NotNull
    private Long customerId;

    @NotNull
    @DecimalMin("0.0")
    private BigDecimal amount;

    @NotNull
    @DecimalMin("0.1")
    @DecimalMax("0.5")
    private BigDecimal interestRate;

    @NotNull
    private Integer numberOfInstallments;
}
