package com.alico.paymentexecution.repository;

import com.alico.paymentexecution.domain.CompensationAuditEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CompensationAuditRepository extends JpaRepository<CompensationAuditEntry, Long> {
    Optional<CompensationAuditEntry> findByTransactionReference(String transactionReference);
}
