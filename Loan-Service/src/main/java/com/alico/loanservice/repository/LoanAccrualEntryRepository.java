package com.alico.loanservice.repository;

import com.alico.loanservice.entity.LoanAccrualEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;

public interface LoanAccrualEntryRepository extends JpaRepository<LoanAccrualEntry, Long> {
    Optional<LoanAccrualEntry> findByAgreementUUIDAndBusinessDate(String agreementUUID, LocalDate businessDate);
}
