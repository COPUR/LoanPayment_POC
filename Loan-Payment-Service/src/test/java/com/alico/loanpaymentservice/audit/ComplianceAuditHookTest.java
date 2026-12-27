package com.alico.loanpaymentservice.audit;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;

class ComplianceAuditHookTest {

    @Test
    void recordsComplianceAuditWithoutError() {
        ComplianceAuditHook hook = new ComplianceAuditHook();
        assertThatCode(() -> hook.recordComplianceAudit("actor-1", "SUBMIT_PAYMENT", "arr-1", "ALLOWED"))
                .doesNotThrowAnyException();
    }
}
