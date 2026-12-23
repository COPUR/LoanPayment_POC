package com.alico.loanpaymentservice.repository;

import com.alico.loanpaymentservice.entity.LoanPaymentTx;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LoanPaymentTxRepository extends JpaRepository<LoanPaymentTx, Long> {
    Optional<LoanPaymentTx> findByIdempotencyKey(String idempotencyKey);
}