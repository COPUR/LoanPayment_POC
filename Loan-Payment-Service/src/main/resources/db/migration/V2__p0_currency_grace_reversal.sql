ALTER TABLE loan_payment.loan_payment_arrangements
    ADD COLUMN IF NOT EXISTS currency VARCHAR(3) NOT NULL DEFAULT 'USD';

ALTER TABLE loan_payment.loan_payment_tx
    ADD COLUMN IF NOT EXISTS reversed BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE loan_payment.loan_payment_tx
    ADD COLUMN IF NOT EXISTS reversal_reference VARCHAR(255);
