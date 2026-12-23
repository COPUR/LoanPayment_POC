package com.alico.currentaccount.service;

import com.alico.currentaccount.domain.RejectedDebitAudit;
import com.alico.currentaccount.repository.RejectedDebitAuditRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class DebitAuditService {

    private final RejectedDebitAuditRepository auditRepo;

    public DebitAuditService(RejectedDebitAuditRepository auditRepo) {
        this.auditRepo = auditRepo;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRejectedDebit(
            String transactionReference,
            String accountId,
            BigDecimal amount,
            String currency,
            String reasonCode,
            String reasonDetail) {
        RejectedDebitAudit audit = new RejectedDebitAudit();
        audit.setTransactionReference(transactionReference != null ? transactionReference : "UNKNOWN");
        audit.setAccountId(accountId != null ? accountId : "UNKNOWN");
        audit.setAmount(amount);
        audit.setCurrency(currency);
        audit.setReasonCode(reasonCode);
        audit.setReasonDetail(reasonDetail != null ? reasonDetail : reasonCode);
        auditRepo.save(audit);
    }
}
