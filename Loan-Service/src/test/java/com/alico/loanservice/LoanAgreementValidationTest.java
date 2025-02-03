package com.alico.loanservice;

import com.alico.loanservice.entity.LoanAgreement;
import org.javamoney.moneta.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import javax.money.Monetary;
import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import javax.validation.ValidatorFactory;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
public class LoanAgreementValidationTest {

    private Validator validator;

    @BeforeEach
    public void setUp() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @Test
    public void testValidLoanAgreement() {
        LoanAgreement loanAgreement = new LoanAgreement(
                1L,
                Map.of("rule1", "value1"),
                Money.of(1000, Monetary.getCurrency("USD")),
                5.0,
                "payeeCIF",
                "payerCIF",
                Money.of(50, Monetary.getCurrency("USD")),
                6,
                "productType",
                "status",
                "type"
        );

        Set<ConstraintViolation<LoanAgreement>> violations = validator.validate(loanAgreement);
        assertEquals(0, violations.size());
    }

    @Test
    public void testInvalidInstallments() {
        LoanAgreement loanAgreement = new LoanAgreement(
                1L,
                Map.of("rule1", "value1"),
                Money.of(1000, Monetary.getCurrency("USD")),
                5.0,
                "payeeCIF",
                "payerCIF",
                Money.of(50, Monetary.getCurrency("USD")),
                5, // Invalid installments
                "productType",
                "status",
                "type"
        );

        Set<ConstraintViolation<LoanAgreement>> violations = validator.validate(loanAgreement);
        assertEquals(1, violations.size());
        assertEquals("Installments must be one of the following values: 3, 6, 9, 12", violations.iterator().next().getMessage());
    }
}