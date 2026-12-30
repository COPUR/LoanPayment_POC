@UC-ELMS-02 @ELMS-FS-DEP-01 @ELMS-F-DEP-01 @ELMS-115 @mvp-1
Feature: LoanPayment_POC Dependency Modernization — Spring Boot 4.2.1 & Full Stack Upgrade (ELMS-115)
  As a Platform Engineering and Security team
  I want to upgrade all 7 LoanPayment_POC modules to Spring Boot 4.2.1, Spring Cloud 2026.0.1, Temporal 1.42.0, Kafka 4.4.0, jjwt 0.13.0, and Gradle 9.9.4 on Java 25 LTS
  So that EOL Spring Boot 3.5.x CRITICAL CVEs are eliminated, ci/trivy and ci/osv pass cleanly, and every version change passes RULE-GATE-04

  # WorkflowIdPattern: /lend/loanpayment-poc-dep-upgrade/dependency-modernization/mvp-1/loanpayment-poc-upgrades/v01/upgrade-stack

  Background:
    Given the locked test Elms115DepUpgradesLockedTest is committed read-only (chmod 444) before any build or code changes
    And PR #13 is left untouched

  Scenario: All 7 modules run on Spring Boot 4.2.1 and Gradle 9.9.4 on Java 25 LTS
    When all 7 build.gradle and gradle-wrapper.properties files are verified
    Then every module declares org.springframework.boot 4.2.1 and Gradle 9.9.4
    And .security/cve-baseline.json reports 0 CRITICAL findings

  Scenario: Every version upgrade passes the RULE-GATE-04 feature-adoption gate
    When docs/audit/ELMS-115-FEATURE-ADOPTION.md is inspected
    Then every upgraded library records its release-notes diff and adoption card or no-adoption decision
