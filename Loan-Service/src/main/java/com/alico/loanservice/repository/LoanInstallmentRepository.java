package com.alico.loanservice.repository;

import com.alico.loanservice.entity.LoanInstallment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LoanInstallmentRepository extends JpaRepository<LoanInstallment, Long> {
    List<LoanInstallment> findByAgreementUUIDOrderByInstallmentNumberAsc(String agreementUUID);
    Optional<LoanInstallment> findByAgreementUUIDAndInstallmentNumber(String agreementUUID, Integer installmentNumber);
}
