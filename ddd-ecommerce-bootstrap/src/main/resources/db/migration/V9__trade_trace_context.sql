ALTER TABLE t_payment ADD COLUMN pay_trace_id varchar(32);
ALTER TABLE t_payment ADD COLUMN refund_trace_id varchar(32);
ALTER TABLE t_payment ADD COLUMN refund_requested_at timestamp with time zone;
ALTER TABLE t_order_paid_outbox ADD COLUMN trace_id varchar(32);

UPDATE t_payment AS payment
SET refund_requested_at = orders.cancelled_at
FROM t_order AS orders
WHERE payment.order_id = orders.order_id
  AND payment.status IN ('REFUND_PENDING', 'REFUNDED')
  AND orders.cancelled_at IS NOT NULL;
