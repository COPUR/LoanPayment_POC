package com.alico.loanservice.infrastructure.adapter.persistence.entity;

import com.alico.loanservice.entity.LoanAgreementStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Entity
@Table(
        name = "loan_execution",
        indexes = {
                @Index(name = "idx_execution_uuid", columnList = "execution_uuid", unique = true),
                @Index(name = "idx_agreement_uuid", columnList = "agreement_uuid"),
                @Index(name = "idx_status", columnList = "execution_status")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class LoanExecutionJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "execution_uuid", unique = true, nullable = false)
    private String executionUUID;

    @Column(name = "agreement_uuid")
    private String agreementUUID;

    @Enumerated(EnumType.STRING)
    @Column(name = "execution_status", nullable = false)
    private LoanAgreementStatus enumLoanExecutionStatus;

    @Version
    @Column(name = "version", nullable = false)
    private Long loanExecutionVersion;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    @Column(name = "disbursement_date")
    private LocalDate disbursementDate;

    public LoanExecutionJpaEntity(String agreementUUID, LoanAgreementStatus enumLoanExecutionStatus) {
        this.agreementUUID = agreementUUID;
        this.enumLoanExecutionStatus = enumLoanExecutionStatus;
    }
}