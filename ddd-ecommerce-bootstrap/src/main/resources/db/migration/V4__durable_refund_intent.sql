ALTER TABLE t_payment DROP CONSTRAINT IF EXISTS t_payment_status_check;
ALTER TABLE t_payment ADD CONSTRAINT t_payment_status_check
    CHECK (status IN ('CREATED', 'SUCCESS', 'FAILED', 'REFUND_PENDING', 'REFUNDED'));

CREATE INDEX ix_payment_due_refund
    ON t_payment (dispatch_after NULLS FIRST, payment_no)
    WHERE status = 'REFUND_PENDING';
