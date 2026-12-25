@UC-ELMS-04 @ELMS-FS-GP-01 @ELMS-F-GP-03 @ELMS-110 @mvp-1
Feature: LoanPayment_POC Fix Area B — Monetary Precision & Controller Deduplication (ELMS-110)
  As a Core Lending Engineering team
  I want monetary threshold checks in LoanPaymentsController to use exact BigDecimal arithmetic and eliminate duplicate controller code
  So that high-value monetary comparisons never suffer IEEE-754 floating-point precision loss while preserving both /payment/loan and /api/v1/payment/loan API compatibility

  # WorkflowIdPattern: /lend/loanpayment-poc-gp/golden-principles-conformance/mvp-1/lp-gp-fix-b-outbox/v01/fix-monetary-and-dedup

  Background:
    Given the ELMS-108 audit scorecard recorded 2x [BLOCKER][RULE-DB-02] Double.parseDouble in LoanPaymentsController and [STANDARD][GP-08] duplicate controller
    And the locked test Elms110FixAreaBLockedTest is committed read-only (chmod 444) before any production changes

  Scenario: Monetary thresholds use exact BigDecimal semantics without floating-point precision loss
    Given MAX_LOANPAYMENT_TOTAL threshold is "1000000000000000.00"
    When a request submits totalAmount "1000000000000000.01"
    Then LoanPaymentsController rejects the request with HTTP 400 Bad Request
    And neither unversioned nor v1 LoanPaymentsController uses Double.parseDouble or doubleValue

  Scenario: Unversioned LoanPaymentsController delegates to v1 without duplicating business logic
    When inspecting controller/LoanPaymentsController.java and controller/v1/LoanPaymentsController.java
    Then controller/LoanPaymentsController extends v1.LoanPaymentsController while preserving /payment/loan compatibility
