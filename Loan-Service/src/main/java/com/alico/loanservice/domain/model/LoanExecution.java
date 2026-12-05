package com.alico.loanservice.domain.model;

import com.alico.loanservice.entity.LoanAgreementStatus;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
public class LoanExecution {

    private Long id;

    private String executionUUID;

    private String agreementUUID;

    private LoanAgreementStatus enumLoanExecutionStatus;

    private Long loanExecutionVersion;

    private LocalDate disbursementDate;

    public LoanExecution(String agreementUUID, LoanAgreementStatus enumLoanExecutionStatus) {
        this.agreementUUID = agreementUUID;
        this.enumLoanExecutionStatus = enumLoanExecutionStatus;
    }
}