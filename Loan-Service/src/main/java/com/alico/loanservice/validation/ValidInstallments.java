package com.alico.loanservice.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Constraint(validatedBy = InstallmentsValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidInstallments {
    String message() default "Installments must be one of the following values: 3, 6, 9, 12";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}