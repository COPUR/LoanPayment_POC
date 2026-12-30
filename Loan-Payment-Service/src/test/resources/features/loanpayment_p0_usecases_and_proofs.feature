@ELMS-181 @UC-ELMS-181 @ELMS-FS-181 @ELMS-F-181
Feature: LoanPayment POC P0 use cases and concurrency/idempotency/saga proofs

  Scenario: P0 use cases execute with idempotency
    Given a duplicate payment command arrives with the same idempotency key
    When the payment service processes both requests
    Then only one ledger posting is committed and the original result is returned
    And currency invariants hold

  Scenario: Exactly-once posting under concurrency
    Given concurrent payment executions target the same account
    When the concurrency and outbox PoT suite runs
    Then no double posting or lost update occurs
    And outbox delivery is exactly-once

  Scenario: Saga compensation restores consistency
    Given a downstream posting step fails mid-saga
    When Temporal triggers compensation activities
    Then prior reservations are cleanly reversed
    And audit trail records the compensation
