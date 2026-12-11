package com.example.dddecommerce.infrastructure.repository;

import com.example.dddecommerce.application.order.OrderSummaries;
import com.example.dddecommerce.application.order.dto.OrderSummaryDTO;
import com.example.dddecommerce.domain.order.OrderStatus;
import com.example.dddecommerce.domain.shared.model.Money;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 订单列表读侧实现：单条 SQL 直接产出 DTO，不加载任何聚合。
 *
 * 三条设计约束：
 * 1. **不复用 PO / Hibernate**：查询侧走原生 SQL 才能精确控制取哪些列、
 *    也才能避免"加载聚合"带来的额外查询与对象分配；
 * 2. **只有一条 SQL**：明细条数用相关子查询算出，不做 N+1。
 *    依赖 V14 迁移补上的 {@code ix_order_item_order} 索引，否则是表扫描；
 * 3. **输出与聚合路径完全一致**：金额仍用 {@code Money} 格式化（"¥5999.00"），
 *    状态描述仍取自 {@code OrderStatus}，保证前端契约不变。
 */
@Component
@RequiredArgsConstructor
public class JdbcOrderSummaries implements OrderSummaries {

    private static final String SQL = """
            SELECT o.order_id,
                   o.status,
                   o.total_amount,
                   o.currency,
                   o.created_at,
                   (SELECT COUNT(*) FROM t_order_item i WHERE i.order_id = o.order_id) AS item_count
            FROM t_order o
            WHERE o.customer_id = :customerId
            ORDER BY o.created_at DESC
            """;

    private final JdbcClient jdbc;

    @Override
    public List<OrderSummaryDTO> listByCustomer(String customerId) {
        return jdbc.sql(SQL)
                .param("customerId", customerId)
                .query((rs, rowNum) -> {
                    String status = rs.getString("status");
                    Money total = Money.of(rs.getBigDecimal("total_amount"), rs.getString("currency"));
                    OffsetDateTime createdAt = rs.getObject("created_at", OffsetDateTime.class);
                    return new OrderSummaryDTO(
                            rs.getString("order_id"),
                            status,
                            OrderStatus.valueOf(status).getDescription(),
                            total.toString(),
                            rs.getInt("item_count"),
                            createdAt == null ? null : createdAt.toInstant());
                })
                .list();
    }
}
