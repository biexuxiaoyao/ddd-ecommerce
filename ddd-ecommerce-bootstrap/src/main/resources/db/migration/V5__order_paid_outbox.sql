CREATE TABLE t_order_paid_outbox (
    event_id uuid PRIMARY KEY,
    order_id varchar(32) NOT NULL,
    payload text NOT NULL,
    created_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    claim_token uuid,
    claim_until timestamp with time zone,
    published_at timestamp with time zone
);

CREATE INDEX ix_order_paid_outbox_unpublished
    ON t_order_paid_outbox (created_at, event_id)
    WHERE published_at IS NULL;
