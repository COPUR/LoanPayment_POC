package com.alico.loanpaymentservice.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * RULE-SEC-10 compliance_audit hook using REQUIRES_NEW isolation.
 */
@Component
public class ComplianceAuditHook {

    private static final Logger log = LoggerFactory.getLogger(ComplianceAuditHook.class);

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordComplianceAudit(String actor, String action, String resourceRef, String outcome) {
        log.info("compliance_audit actor={} action={} resource={} outcome={}", actor, action, resourceRef, outcome);
    }
}
