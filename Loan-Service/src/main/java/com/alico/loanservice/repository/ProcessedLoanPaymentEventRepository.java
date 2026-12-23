package com.alico.loanservice.repository;

import com.alico.loanservice.entity.ProcessedLoanPaymentEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedLoanPaymentEventRepository extends JpaRepository<ProcessedLoanPaymentEvent, Long> {
    boolean existsByTxId(Long txId);
}
