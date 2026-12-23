-- Clean up any leftover tables if they exist (safe for repeated dev cycles)
DROP TABLE IF EXISTS loan_payment_arrangements;
DROP TABLE IF EXISTS loan_payment_tx;
DROP TABLE IF EXISTS outbox_events;

-- LoanPaymentArrangement table
CREATE TABLE loan_payment_arrangements (
                                           id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                           arrangement_uuid VARCHAR(100) NOT NULL UNIQUE,
                                           loan_agreement_uuid VARCHAR(100),
                                           total_amount DECIMAL(10,2),
                                           remaining_amount DECIMAL(10,2) CHECK (remaining_amount >= 0),
                                           paid_amount DECIMAL(10,2),
                                           unapplied_suspense DECIMAL(10,2) NOT NULL DEFAULT 0.00 CHECK (unapplied_suspense >= 0),
                                           installment_size INT,
                                           expected_payment_date TIMESTAMP,
                                           arrangement_version BIGINT,
                                           created_at TIMESTAMP,
                                           updated_at TIMESTAMP
);

-- Payment transactions table
CREATE TABLE loan_payment_tx (
                                 id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                 arrangement_id BIGINT NOT NULL,
                                 pay_amount DECIMAL(10,2),
                                 discount DECIMAL(10,2),
                                 penalty DECIMAL(10,2),
                                 final_paid_amount DECIMAL(10,2),
                                 applied_amount DECIMAL(10,2),
                                 suspense_amount DECIMAL(10,2),
                                 idempotency_key VARCHAR(255) UNIQUE,
                                 request_fingerprint VARCHAR(128),
                                 account_id VARCHAR(100),
                                 currency VARCHAR(16),
                                 payment_date TIMESTAMP,
                                 created_at TIMESTAMP,
                                 FOREIGN KEY (arrangement_id) REFERENCES loan_payment_arrangements(id)
);

-- Outbox table for reliable event publishing
CREATE TABLE outbox_events (
                               id BIGINT AUTO_INCREMENT PRIMARY KEY,
                               aggregate_type VARCHAR(50),
                               aggregate_id VARCHAR(100),
                               event_type VARCHAR(50),
                               payload_json CLOB,
                               published BOOLEAN DEFAULT FALSE,
                               created_at TIMESTAMP,
                               updated_at TIMESTAMP
);