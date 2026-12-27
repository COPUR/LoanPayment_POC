@lend @mvp @mvp2 @UC-ELMS-21 @ELMS-FS-21 @ELMS-F21 @p0 @regression
Feature: LoanPayment_POC golden principles additions
  Scenario: Applicability ADR, PgBouncer transaction pooling, verify-full TLS, audit hooks, open-in-view=false, and non-root Dockerfiles apply
    Given the 6 JPA services, 5 Dockerfiles, PgBouncer config, and docs/adr/
    When GoldenPrinciplesAdditionsLockedTest runs
    Then RULE-DB-14/SEC-11 ADR, verify-full, prepareThreshold=0, pool_mode=transaction, compliance_audit, open-in-view=false, and non-root USER apply
