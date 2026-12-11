CREATE TABLE t_payment_review (
    review_id varchar(72) PRIMARY KEY,
    payment_no varchar(32) NOT NULL,
    operation varchar(16) NOT NULL,
    expected_amount numeric(14,4) NOT NULL,
    expected_currency varchar(3) NOT NULL,
    observed_amount numeric(14,4),
    observed_currency varchar(3),
    first_seen_at timestamp with time zone NOT NULL,
    last_seen_at timestamp with time zone NOT NULL,
    resolved_at timestamp with time zone
);
