ALTER TABLE t_sku ADD COLUMN currency varchar(3) NOT NULL DEFAULT 'CNY';
ALTER TABLE t_order ADD COLUMN currency varchar(3) NOT NULL DEFAULT 'CNY';
ALTER TABLE t_order_item ADD COLUMN currency varchar(3) NOT NULL DEFAULT 'CNY';
ALTER TABLE t_payment ADD COLUMN currency varchar(3) NOT NULL DEFAULT 'CNY';

ALTER TABLE t_sku ALTER COLUMN price TYPE numeric(14,4);
ALTER TABLE t_order ALTER COLUMN total_amount TYPE numeric(14,4);
ALTER TABLE t_order_item ALTER COLUMN unit_price TYPE numeric(14,4);
ALTER TABLE t_payment ALTER COLUMN amount TYPE numeric(14,4);
