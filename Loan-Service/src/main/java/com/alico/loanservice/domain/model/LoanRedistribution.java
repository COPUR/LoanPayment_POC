package com.alico.loanservice.domain.model;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LoanRedistribution {

        private Long id;

            private LoanAgreement loanAgreement;

    private String details; // JSON or text describing how installments are redistributed


}