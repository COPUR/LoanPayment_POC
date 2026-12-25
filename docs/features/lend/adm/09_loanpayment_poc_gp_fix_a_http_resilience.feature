@UC-ELMS-04 @ELMS-FS-GP-01 @ELMS-F-GP-02 @ELMS-109 @mvp-1
Feature: LoanPayment_POC Fix Area A — Transactional Outbox & DB Session Hygiene (ELMS-109)
  As a Platform Engineering and Banking Architecture team
  I want all 4 outbox relays to never hold @Transactional open across blocking Kafka I/O while preserving FOR UPDATE SKIP LOCKED, and all 6 JPA services to disable open-in-view
  So that database connections and row locks are never exhausted during broker latency or view rendering

  # WorkflowIdPattern: /lend/loanpayment-poc-gp/golden-principles-conformance/mvp-1/lp-gp-fix-a-http/v01/fix-outbox-and-osiv

  Background:
    Given the ELMS-108 audit scorecard recorded 4x [BLOCKER][RULE-DB-09] outbox relays and [CRITICAL][RULE-DB-13] open-in-view across 6 JPA services
    And the locked test Elms109FixAreaALockedTest is committed read-only (chmod 444) before any production changes

  Scenario: All 4 outbox relays separate DB transactions from Kafka network I/O while preserving FOR UPDATE SKIP LOCKED
    When CurrentAccountOutboxRelay, PaymentExecutionOutboxRelay, Loan-Payment-Service OutboxPublisher, and Loan-Service OutboxPublisher publish pending events
    Then none of their publishOutboxEvents methods are annotated with @Transactional
    And all 4 outbox repositories retain FOR UPDATE SKIP LOCKED batch queries

  Scenario: All 6 JPA services explicitly disable spring.jpa.open-in-view
    When the 6 JPA application.yml configurations are loaded
    Then every JPA service sets open-in-view to false
