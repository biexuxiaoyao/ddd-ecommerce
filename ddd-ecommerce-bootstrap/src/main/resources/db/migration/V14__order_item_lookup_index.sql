-- 订单明细按订单查询的索引。
--
-- t_order_item.order_id 上只有外键约束（REFERENCES t_order），
-- 而外键**不会**自动创建索引：
--   - PostgreSQL 只保证引用完整性，不会在引用列上建索引
--   - 很多人误以为"有 FK 就有索引"，这是慢查询最常见的成因之一
--
-- 订单列表的读侧投影要按 order_id 统计每个订单的明细条数，
-- 没有这个索引就会对 t_order_item 做全表扫描。

CREATE INDEX ix_order_item_order ON t_order_item (order_id);
