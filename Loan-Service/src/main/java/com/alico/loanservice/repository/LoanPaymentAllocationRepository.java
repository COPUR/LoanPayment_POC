package com.alico.loanservice.repository;

import com.alico.loanservice.entity.LoanPaymentAllocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LoanPaymentAllocationRepository extends JpaRepository<LoanPaymentAllocation, Long> {
    Optional<LoanPaymentAllocation> findByTransactionReference(String transactionReference);
}
