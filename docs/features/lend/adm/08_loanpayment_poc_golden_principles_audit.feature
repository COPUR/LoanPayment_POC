@UC-ELMS-04 @ELMS-FS-GP-01 @ELMS-F-GP-01 @ELMS-108 @mvp-1
Feature: LoanPayment_POC Golden Principles v4.0 Conformance Audit (ELMS-108)
  As an Architecture Governance and Platform Engineering team
  I want a read-only Golden Principles v4.0 and banking-rules conformance audit across all 7 LoanPayment_POC modules at commit 1944d9d
  So that every BLOCKER, CRITICAL, and STANDARD finding is mapped to Fix Areas A through F (Dispatch 2..7) without disturbing PR #13

  # WorkflowIdPattern: /lend/loanpayment-poc-gp/golden-principles-conformance/mvp-1/lp-gp-audit/v01/audit-scorecard

  Background:
    Given the target repository is "COPUR/LoanPayment_POC" at baseline commit "1944d9d"
    And the 7 audited modules are Bank-Wide-Services, Current-Account-Service, Gateway, General-Transaction-Services, Loan-Payment-Service, Loan-Service, and Payment-Execution-Service

  Scenario: Read-only audit confirms or refutes all candidate findings with exact file:line evidence
    When the auditor inspects RestDomainPorts timeouts, all 4 outbox relays, and JwtTokenService aud handling
    Then RestDomainPorts missing connect/read timeouts is confirmed as [CRITICAL][GP-22]
    And all 4 outbox relays holding @Transactional across blocking Kafka I/O are confirmed as [BLOCKER][RULE-DB-09]
    And JwtTokenService missing aud claim issuance and validation is confirmed as [CRITICAL][GP-11]

  Scenario: Audit evaluates banking rules, Trivy/OSV CVE baseline, PR #13 conflicts, and positive controls
    When the auditor evaluates Golden Principles v4.0 (00..40) and banking rules (RULE-DB-02, RULE-DB-03, RULE-DB-09, RULE-DB-12, RULE-DB-13, RULE-BIAN-01..04)
    Then every finding is emitted in "[SEVERITY][RULE-ID] file:line" format
    And all findings are grouped into Fix Areas A through F (Dispatch 2..7)
    And PR #13 overlap files are documented while leaving PR #13 untouched
    And any open BLOCKER keeps the conformance gate red until resolved in subsequent dispatches
