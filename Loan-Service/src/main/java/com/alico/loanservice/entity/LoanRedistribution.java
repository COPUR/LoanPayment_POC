package com.alico.loanservice.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "loan_redistribution")
public class LoanRedistribution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name="loan_agreement_id", nullable = false)
    private LoanAgreement loanAgreement;

    @Column(columnDefinition = "TEXT")
    private String details; // JSON or text describing how installments are redistributed


}