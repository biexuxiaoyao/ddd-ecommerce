CREATE TABLE IF NOT EXISTS tcc_transaction (
    id uuid PRIMARY KEY,
    stock bigint NOT NULL CHECK (stock > 0),
    wallet_cents bigint NOT NULL CHECK (wallet_cents > 0),
    status varchar(16) NOT NULL CHECK (status IN ('TRYING', 'CONFIRMING', 'CANCELLING', 'CONFIRMED', 'CANCELLED')),
    try_until timestamp with time zone NOT NULL,
    next_attempt_at timestamp with time zone NOT NULL
);

CREATE INDEX IF NOT EXISTS ix_tcc_due ON tcc_transaction (status, next_attempt_at);
