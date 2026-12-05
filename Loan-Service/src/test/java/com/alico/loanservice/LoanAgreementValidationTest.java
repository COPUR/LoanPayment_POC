package com.alico.loanservice;

import com.alico.loanservice.dto.LoanRequestDto;
import com.alico.loanservice.entity.LoanAgreementStatus;
import com.alico.loanservice.entity.LoanCurrency;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class LoanAgreementValidationTest {

    private Validator validator;

    @BeforeEach
    public void setUp() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    private LoanRequestDto validRequest(int installments) {
        LoanRequestDto dto = new LoanRequestDto();
        dto.setAgreementUUID("agreement-1");
        dto.setInterestRate(BigDecimal.valueOf(5.5));
        dto.setLoanProductType("PERSONAL");
        dto.setLoanServiceFees(BigDecimal.valueOf(50.0));
        dto.setPayeeCif("CIF-123");
        dto.setInstallments(installments);
        dto.setLoanAmount(BigDecimal.valueOf(10000.0));
        dto.setEnumLoanAgreementStatus(LoanAgreementStatus.ACTIVE);
        dto.setLoanCurrency(LoanCurrency.USD);
        dto.setLoanVersion(0L);
        return dto;
    }

    @Test
    public void testValidLoanAgreement() {
        LoanRequestDto request = validRequest(12);
        Set<ConstraintViolation<LoanRequestDto>> violations = validator.validate(request);
        assertEquals(0, violations.size());
    }

    @Test
    public void testInvalidInstallments() {
        LoanRequestDto request = validRequest(7);
        Set<ConstraintViolation<LoanRequestDto>> violations = validator.validate(request);
        assertEquals(1, violations.size());
        assertEquals(
                "Installments must be one of the following values: 3, 6, 9, 12",
                violations.iterator().next().getMessage());
    }
}
