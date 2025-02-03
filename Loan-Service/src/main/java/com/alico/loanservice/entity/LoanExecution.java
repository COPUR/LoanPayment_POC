package com.alico.loanservice.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.UUID;
@Getter
@Setter
@Entity
@Table(name = "loan_execution")
public class LoanExecution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="execution_uuid", unique=true, nullable=false)
    private String executionUUID; // for idempotency or external reference

    @ManyToOne
    @JoinColumn(name="loan_agreement_id", nullable = false)
    private LoanAgreement loanAgreement;

    private String status; // e.g. onGoing, reimbursement, closed
    private String installmentAmountList; // store as JSON or comma list
    private String installmentDateList;   // same approach
    private LocalDateTime disbursementDate;

    @PrePersist
    private void onPrePersist() {
        if (executionUUID == null) {
            executionUUID = UUID.randomUUID().toString();
        }
    }

}
