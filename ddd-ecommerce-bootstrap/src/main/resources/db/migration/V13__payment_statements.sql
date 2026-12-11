CREATE TABLE t_payment_statement (
    batch_id varchar(32) PRIMARY KEY,
    channel varchar(20) NOT NULL,
    bill_date date NOT NULL,
    content_digest varchar(64) NOT NULL,
    imported_at timestamp with time zone NOT NULL,
    channel_rows integer NOT NULL,
    matched integer NOT NULL,
    differences integer NOT NULL,
    UNIQUE (channel, bill_date)
);

CREATE TABLE t_payment_statement_difference (
    batch_id varchar(32) NOT NULL REFERENCES t_payment_statement(batch_id),
    kind varchar(20) NOT NULL,
    reference_no varchar(32) NOT NULL,
    issue varchar(24) NOT NULL,
    local_payment_no varchar(32),
    local_txn_no varchar(64),
    local_amount_minor bigint,
    local_currency varchar(3),
    local_confirmed_at timestamp with time zone,
    channel_payment_no varchar(32),
    channel_txn_no varchar(64),
    channel_amount_minor bigint,
    channel_currency varchar(3),
    channel_occurred_at timestamp with time zone,
    PRIMARY KEY (batch_id, kind, reference_no)
);

CREATE INDEX ix_payment_statement_capture ON t_payment (channel, paid_at);
CREATE INDEX ix_payment_statement_refund ON t_payment (channel, refunded_at);
CREATE INDEX ix_payment_statement_partial_refund ON t_partial_refund (confirmed_at, payment_no)
    WHERE status = 'SUCCEEDED';
