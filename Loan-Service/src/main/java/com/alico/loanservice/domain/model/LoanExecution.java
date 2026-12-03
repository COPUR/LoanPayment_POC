package com.alico.loanservice.domain.model;

import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

        name = "loan_execution",
        indexes = {
                @Index(name = "idx_execution_uuid", columnList = "execution_uuid", unique = true),
                @Index(name = "idx_agreement_uuid", columnList = "agreement_uuid"),
                @Index(name = "idx_status", columnList = "execution_status")
        }
)
@Getter
@Setter
public class LoanExecution {

        private Long id;

        private String executionUUID;

        private String agreementUUID;

    @Enumerated(EnumType.STRING)
        private LoanAgreementStatus enumLoanExecutionStatus;

    @Version
        private Long loanExecutionVersion;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
        private LocalDate disbursementDate;

    public LoanExecution(String agreementUUID, LoanAgreementStatus enumLoanExecutionStatus) {
        this.agreementUUID = agreementUUID;
        this.enumLoanExecutionStatus = enumLoanExecutionStatus;
    }
}