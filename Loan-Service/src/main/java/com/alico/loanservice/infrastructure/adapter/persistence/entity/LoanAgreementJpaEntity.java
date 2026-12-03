package com.alico.loanservice.infrastructure.adapter.persistence.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.validator.constraints.UUID;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "loan_agreement")
public class LoanAgreementJpaEntity {

    @Id
    @UUID
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="agreement_uuid", unique = true, nullable = false)
    private String agreementUUID; // for idempotency or external reference

    private BigDecimal interestRate;
    private String loanProductType;
    private BigDecimal loanServiceFees;
    private String payeeCif;
    private Integer installments;
    private BigDecimal loanAmount;
    @Version
    private Long loanVersion;   // for optimistic concurrency




    @Enumerated(EnumType.STRING)
    private LoanAgreementStatus enumLoanAgreementStatus;

    @Enumerated(EnumType.STRING)
    private LoanCurrency loanCurrency;

    @Column(name="creation_timestamp")
    private LocalDateTime creationTimestamp = LocalDateTime.now();
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;


}