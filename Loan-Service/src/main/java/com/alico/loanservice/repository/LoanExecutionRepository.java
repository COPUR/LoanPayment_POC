package com.alico.loanservice.repository;

import com.alico.loanservice.entity.LoanAgreementStatus;
import com.alico.loanservice.entity.LoanExecution;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface LoanExecutionRepository extends JpaRepository<LoanExecution, Long> {

    /**
     * Optional custom finder to retrieve a LoanExecution by its unique executionUUID.
     */
    Optional<LoanExecution> findByAgreementUUID(String agreementUUID);
    Optional<LoanExecution> findByExecutionUUID(String executionUUID);
    Optional<LoanExecution> findByEnumLoanExecutionStatus(LoanAgreementStatus status);

    // Add more custom queries here if needed
}