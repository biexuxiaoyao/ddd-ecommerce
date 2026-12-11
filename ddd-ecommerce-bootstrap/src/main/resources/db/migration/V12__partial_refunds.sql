CREATE TABLE t_partial_refund (
    refund_no varchar(32) PRIMARY KEY,
    payment_no varchar(32) NOT NULL,
    order_id varchar(32) NOT NULL,
    request_key varchar(128) NOT NULL,
    amount_minor bigint NOT NULL CHECK (amount_minor > 0),
    currency varchar(3) NOT NULL,
    status varchar(16) NOT NULL CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED')),
    requested_at timestamp with time zone NOT NULL,
    confirmed_at timestamp with time zone,
    dispatch_after timestamp with time zone,
    claim_token varchar(36),
    channel_txn_no varchar(64),
    last_issue varchar(32),
    trace_id varchar(32),
    CONSTRAINT uq_partial_refund_key UNIQUE (payment_no, request_key)
);
CREATE INDEX ix_partial_refund_due ON t_partial_refund (status, dispatch_after);
CREATE INDEX ix_partial_refund_order ON t_partial_refund (order_id, requested_at);
