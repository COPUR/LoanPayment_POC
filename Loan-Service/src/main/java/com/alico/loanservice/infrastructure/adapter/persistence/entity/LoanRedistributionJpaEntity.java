package com.alico.loanservice.infrastructure.adapter.persistence.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "loan_redistribution")
public class LoanRedistributionJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name="loan_agreement_id", nullable = false)
    private LoanAgreementJpaEntity loanAgreement;

    @Lob
    private String details; // JSON or text describing how installments are redistributed


}