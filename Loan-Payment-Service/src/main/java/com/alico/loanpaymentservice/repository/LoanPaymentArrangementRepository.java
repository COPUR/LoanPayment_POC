package com.alico.loanpaymentservice.repository;

import com.alico.loanpaymentservice.entity.LoanPaymentArrangement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LoanPaymentArrangementRepository extends JpaRepository<LoanPaymentArrangement, Long> {
    Optional<LoanPaymentArrangement> findByArrangementUUID(String arrangementUUID);
}