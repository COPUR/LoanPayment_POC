@UC-ELMS-04 @ELMS-FS-GP-01 @ELMS-F-GP-05 @ELMS-112 @mvp-1
Feature: LoanPayment_POC Fix Area D — Auth JWT aud/iss, Kafka Deserialization & CORS Hardening (ELMS-112)
  As an Application Security and Platform Engineering team
  I want to eliminate wildcard Kafka JSON deserialization, enforce JWT aud and iss claims in Gateway JwtTokenService, and replace wildcard CORS headers and origins
  So that untrusted deserialization, cross-audience token confusion, and permissive CORS are blocked across LoanPayment_POC

  # WorkflowIdPattern: /lend/loanpayment-poc-gp/golden-principles-conformance/mvp-1/lp-gp-fix-d-db-bian/v01/fix-auth-kafka-cors

  Background:
    Given the ELMS-108 audit scorecard recorded [BLOCKER][GP-14] spring.json.trusted.packages "*", [CRITICAL][GP-11] missing JWT aud/iss, and [CRITICAL][GP-13] wildcard CORS
    And the locked test Elms112FixAreaDLockedTest is committed read-only (chmod 444) before any production changes

  Scenario: Loan-Service restricts Kafka JSON trusted packages to explicit domain packages
    When inspecting Loan-Service/src/main/resources/application.yml
    Then spring.json.trusted.packages is not "*" and lists explicit domain packages

  Scenario: Gateway JwtTokenService issues and verifies both aud and iss claims
    When JwtTokenService issues a token
    Then the token includes aud and iss claims
    And validateToken rejects any token with missing or mismatched aud or mismatched iss

  Scenario: Gateway CORS configuration uses explicit origins and explicit allowed headers
    When inspecting Gateway/src/main/resources/application.yml
    Then allowedOrigins does not contain wildcard "https://*.alico.com"
    And allowedHeaders does not contain "*"
