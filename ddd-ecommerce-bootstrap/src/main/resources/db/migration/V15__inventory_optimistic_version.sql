-- 给库存行加乐观锁版本号。
--
-- 为什么主链路已经有「条件更新 + SELECT ... FOR UPDATE」还要加版本号：
--   1. 条件更新（reserve）只保护"扣减"这一个动作，不知道整聚合的其它字段是否被改；
--   2. FOR UPDATE 是悲观锁，只在同一事务内有效，跨请求的"读-改-写"保护靠它很贵。
--   @Version 补的是第三种情况：**先读出来、隔一会儿再存回去**的丢失更新。
--
-- ⚠️ 关键：加了 @Version 还不够。
--    InventoryJpaRepository.reserve() 是批量 UPDATE，Hibernate 的版本检查**看不到**它，
--    所以那条 SQL 必须手动 version = version + 1，否则乐观锁形同虚设。
--    这条规则对任何"绕过实体直接改表"的写法都成立。

ALTER TABLE t_inventory ADD COLUMN version bigint NOT NULL DEFAULT 0;
