CREATE TABLE IF NOT EXISTS processed_order_event (
    event_id uuid PRIMARY KEY
);

CREATE TABLE IF NOT EXISTS paid_order_view (
    order_id varchar(32) PRIMARY KEY,
    paid_at timestamp with time zone NOT NULL,
    amount numeric(14,4) NOT NULL,
    currency varchar(3) DEFAULT 'CNY' NOT NULL
);

ALTER TABLE paid_order_view ADD COLUMN IF NOT EXISTS currency varchar(3) DEFAULT 'CNY' NOT NULL;
ALTER TABLE paid_order_view ALTER COLUMN amount SET DATA TYPE numeric(14,4);
