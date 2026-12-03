-- Insert a sample arrangement
INSERT INTO loan_payment_arrangements (
    arrangement_uuid, loan_agreement_uuid, total_amount, remaining_amount, paid_amount,
    installment_size, expected_payment_date, arrangement_version, created_at, updated_at
) VALUES (
             'arr-001', 'loan-1234', 10000.00, 10000.00, 0.00,
             6, '2025-01-01 00:00:00', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
         );

-- Insert a sample outbox event just for demonstration
INSERT INTO outbox_events (
    aggregate_type, aggregate_id, event_type, payload_json, published, created_at, updated_at
) VALUES (
             'PAYMENT_ARRANGEMENT', 'arr-001', 'CREATED',
             '{"arrangementUUID":"arr-001","loanAgreementUUID":"loan-1234","totalAmount":10000.00}',
             false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
         );