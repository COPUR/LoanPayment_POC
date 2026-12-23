@elms-84 @CAP-CI @p0
Feature: Loan Payment Arrangement and Repayment Acceptance Journeys

  Scenario: Create an arrangement and submit a timely payment
    Given an authenticated customer token for arrangement flow
    When the client creates a loan payment arrangement "arr-bdd-1" for loan "loan-bdd-1" with totalAmount 1000.00 in 4 installments due in 10 days
    Then the HTTP response status is 201
    When the client submits a payment of 250.00 on arrangement "arr-bdd-1" with idempotency key "bdd-idem-1"
    Then the HTTP response status is 200
    And the applied amount is 250.00
    And the unapplied suspense amount is 0.00
    And the remaining amount is 750.00

  Scenario: Overpayment caps remaining balance at zero and routes excess to suspense
    Given an authenticated customer token for arrangement flow
    And an existing arrangement "arr-bdd-overpay" for loan "loan-bdd-overpay" with totalAmount 400.00 due in 10 days
    When the client submits a payment of 550.00 on arrangement "arr-bdd-overpay" with idempotency key "bdd-idem-overpay"
    Then the HTTP response status is 200
    And the applied amount is 400.00
    And the unapplied suspense amount is 150.00
    And the remaining amount is 0.00

  Scenario: Idempotent payment replay returns identical transaction and payload mismatch returns 409
    Given an authenticated customer token for arrangement flow
    And an existing arrangement "arr-bdd-idem" for loan "loan-bdd-idem" with totalAmount 500.00 due in 10 days
    When the client submits a payment of 125.00 on arrangement "arr-bdd-idem" with idempotency key "bdd-idem-same"
    Then the HTTP response status is 200
    When the client replays the same payment of 125.00 on arrangement "arr-bdd-idem" with idempotency key "bdd-idem-same"
    Then the HTTP response status is 200
    And the replayed transaction id matches the first payment
    When the client submits a mismatched payment of 130.00 on arrangement "arr-bdd-idem" with idempotency key "bdd-idem-same"
    Then the HTTP response status is 409

  Scenario: Unauthenticated call to submit-payment is rejected with 401
    Given an unauthenticated client
    When the client attempts to submit an unauthenticated payment of 100.00 on arrangement "arr-bdd-unauth"
    Then the HTTP response status is 401

  @elms-80 @CAP-SEC @p0
  Scenario: Customer role cannot mutate admin threshold while Admin role succeeds
    Given an authenticated customer token for arrangement flow
    When the client attempts to create threshold "BDD_MAX_LIMIT" with value "50000" for product "DEFAULT_PRODUCT"
    Then the HTTP response status is 403
    Given an authenticated admin token
    When the client attempts to create threshold "BDD_MAX_LIMIT" with value "50000" for product "DEFAULT_PRODUCT"
    Then the HTTP response status is 201
