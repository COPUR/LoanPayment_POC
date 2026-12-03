package com.alico.loanpaymentservice.repository;

import com.alico.loanpaymentservice.entity.LoanPaymentTx;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoanPaymentTxRepository extends JpaRepository<LoanPaymentTx, Long> {
}