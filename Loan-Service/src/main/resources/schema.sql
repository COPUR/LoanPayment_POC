DROP TABLE IF EXISTS loan_redistribution;
DROP TABLE IF EXISTS loan_execution;
DROP TABLE IF EXISTS loan_products;
DROP TABLE IF EXISTS loan_agreement;

CREATE TABLE loan_agreement (
                                id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                agreement_uuid VARCHAR(36) NOT NULL, -- For idempotency and external references
                                interest_rate DECIMAL(5,2),
                                loan_product_type VARCHAR(50),
                                loan_service_fees DECIMAL(10,2),
                                payee_cif VARCHAR(50),
                                installments INT,
                                monetary_amount DECIMAL(10,2),
                                creation_timestamp TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE loan_products (
                               id BIGINT AUTO_INCREMENT PRIMARY KEY,
                               product_id VARCHAR(50) NOT NULL UNIQUE,
                               ruleset TEXT
);

CREATE TABLE loan_execution (
                                id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                loan_agreement_id BIGINT NOT NULL,
                                execution_uuid VARCHAR(36) NOT NULL,
                                status VARCHAR(20),
                                installment_amount_list VARCHAR(255),
                                installment_date_list VARCHAR(255),
                                disbursement_date TIMESTAMP,
                                FOREIGN KEY (loan_agreement_id) REFERENCES loan_agreement(id)
);

CREATE TABLE loan_redistribution (
                                     id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                     loan_agreement_id BIGINT NOT NULL,
                                     details TEXT,
                                     FOREIGN KEY (loan_agreement_id) REFERENCES loan_agreement(id)
);

CREATE TABLE processed_loan_payment_events (
                                               id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                               tx_id BIGINT NOT NULL UNIQUE,
                                               loan_agreement_uuid VARCHAR(100),
                                               applied_amount DECIMAL(10,2),
                                               processed_at TIMESTAMP
);