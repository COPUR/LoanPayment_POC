package com.alico.loanservice.repository;

import com.alico.loanservice.entity.LoanEodRun;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoanEodRunRepository extends JpaRepository<LoanEodRun, Long> {
    boolean existsByAgreementUUIDAndInstallmentNumberAndActionType(
            String agreementUUID, Integer installmentNumber, String actionType);
}
