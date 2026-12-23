package com.alico.currentaccount.repository;

import com.alico.currentaccount.domain.RejectedDebitAudit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RejectedDebitAuditRepository extends JpaRepository<RejectedDebitAudit, Long> {
    List<RejectedDebitAudit> findByTransactionReference(String transactionReference);
}
