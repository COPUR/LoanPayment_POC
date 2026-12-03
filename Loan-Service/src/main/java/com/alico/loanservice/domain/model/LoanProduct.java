package com.alico.loanservice.domain.model;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LoanProduct {

        private Long id;

        private String productId;

    private String ruleset; // JSON or text describing product rules


}