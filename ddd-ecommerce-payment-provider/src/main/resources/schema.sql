CREATE TABLE IF NOT EXISTS channel_payment (
    payment_no varchar(32) PRIMARY KEY,
    amount numeric(14, 4) NOT NULL CHECK (amount > 0),
    channel varchar(20) NOT NULL,
    currency varchar(3) NOT NULL DEFAULT 'CNY',
    transaction_no varchar(64) NOT NULL,
    refund_transaction_no varchar(64)
);
ALTER TABLE channel_payment ADD COLUMN IF NOT EXISTS currency varchar(3) NOT NULL DEFAULT 'CNY';
ALTER TABLE channel_payment ALTER COLUMN amount NUMERIC(14,4);
ALTER TABLE channel_payment ADD COLUMN IF NOT EXISTS captured_at timestamp with time zone;
ALTER TABLE channel_payment ALTER COLUMN captured_at SET DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE channel_payment ADD COLUMN IF NOT EXISTS refunded_at timestamp with time zone;

CREATE TABLE IF NOT EXISTS channel_partial_refund (
    refund_no varchar(32) PRIMARY KEY,
    payment_no varchar(32) NOT NULL REFERENCES channel_payment(payment_no),
    amount numeric(14,4) NOT NULL CHECK (amount > 0),
    currency varchar(3) NOT NULL,
    channel varchar(20) NOT NULL,
    transaction_no varchar(64) NOT NULL
);
ALTER TABLE channel_partial_refund ADD COLUMN IF NOT EXISTS refunded_at timestamp with time zone;
ALTER TABLE channel_partial_refund ALTER COLUMN refunded_at SET DEFAULT CURRENT_TIMESTAMP;
