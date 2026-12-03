package com.alico.loanservice.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

class InstallmentsValidator implements ConstraintValidator<ValidInstallments, Integer> {

    @Override
    public boolean isValid(Integer value, ConstraintValidatorContext context) {
        return value != null && (value == 3 || value == 6 || value == 9 || value == 12);
    }
}