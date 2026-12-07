ALTER TABLE t_payment ADD COLUMN dispatch_after timestamp(6) with time zone;

CREATE INDEX ix_payment_due_dispatch
    ON t_payment (dispatch_after NULLS FIRST, payment_no)
    WHERE status = 'CREATED';
