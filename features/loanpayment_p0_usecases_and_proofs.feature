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

  @UC-1 @F-ref1 @p0 @elms-85
  Scenario: UC1 Full single-tranche disbursement and schedule activation
    Given an APPROVED loan agreement for 10000.00 USD at 12.00 percent over 12 installments
    When the loan is disbursed in a single tranche to the borrower settlement account
    Then the loan becomes ACTIVE with a 12-installment amortization schedule
    And the borrower settlement account is credited 10000.00 USD
    And a LoanDisbursed event is persisted in the transactional outbox

  @UC-6 @UC-9 @p0 @elms-85
  Scenario: UC6 and UC9 Fee-first waterfall for exact and partial repayments
    Given an ACTIVE loan with scheduled fees, interest and principal
    When an exact installment payment is submitted
    Then fees are settled before interest and principal and the installment becomes PAID
    When a partial payment is submitted on the next installment
    Then interest is settled before principal and the installment becomes PARTIALLY_PAID

  @UC-10 @p0 @saga @elms-85
  Scenario: UC10 Payment reversal restores installment and balance with -REV reference
    Given a settled loan payment with a unique transaction reference
    When the payment is reversed
    Then the installment allocation and outstanding balance are restored
    And a reversal record with the -REV suffix is persisted idempotently

  @UC-16 @UC-18 @UC-19 @REF-LATE-ONCE @p0 @elms-85
  Scenario: UC16 daily accrual, UC18 grace period and UC19 idempotent late fee
    Given an ACTIVE loan with 10000.00 USD principal at 12.00 percent Actual/365 and 5-day grace
    When end-of-day accrual runs once and is retried for the same business date
    Then 3.29 USD is accrued exactly once in the unbilled interest ledger
    When a borrower pays an installment within the 5-day grace period
    Then zero late fee is charged and delinquency remains CURRENT
    When an unpaid installment passes the 5-day grace period and EOD delinquency runs twice
    Then the installment becomes OVERDUE and a 25.00 USD flat late fee is assessed exactly once

  @REF-IDEMP @REF-CCY @REF-CONC @POT-CONC @POT-EO @POT-SAGA @POT-LOAD @elms-86 @elms-87 @elms-88 @elms-89
  Scenario: Automated PoT suite enforces currency, concurrency, SKIP LOCKED outbox and I/O budgets
    Given cross-currency payment attempts, parallel hot-account contention and outbox crash redelivery
    When the automated PoT suite runs across all BIAN domains
    Then mismatched currencies are rejected without ledger mutation
    And concurrent payments produce exact balances with zero lost updates
    And both skip-locked and debezium outbox modes deliver exactly once
    And per-saga SQL and port I/O stays within configured budgets
