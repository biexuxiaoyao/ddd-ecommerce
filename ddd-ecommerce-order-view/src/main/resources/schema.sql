CREATE TABLE IF NOT EXISTS processed_order_event (
    event_id uuid PRIMARY KEY
);

CREATE TABLE IF NOT EXISTS paid_order_view (
    order_id varchar(32) PRIMARY KEY,
    paid_at timestamp with time zone NOT NULL,
    amount numeric(12,2) NOT NULL
);
