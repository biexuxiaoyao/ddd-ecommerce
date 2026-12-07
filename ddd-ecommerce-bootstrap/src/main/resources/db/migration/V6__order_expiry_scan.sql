CREATE INDEX ix_order_expiry_scan ON t_order (status, created_at, order_id);
