package com.alico.paymentexecution.repository;

import com.alico.paymentexecution.domain.PaymentControlRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PaymentControlRecordRepository extends JpaRepository<PaymentControlRecord, Long> {
    Optional<PaymentControlRecord> findByTransactionReference(String transactionReference);
}
