CREATE TABLE IF NOT EXISTS channel_payment (
    payment_no varchar(32) PRIMARY KEY,
    amount numeric(12, 2) NOT NULL CHECK (amount > 0),
    channel varchar(20) NOT NULL,
    transaction_no varchar(64) NOT NULL,
    refund_transaction_no varchar(64)
);
