package com.example.dddecommerce.application.order.dto;

import java.time.Instant;

/**
 * 订单列表项查询结果（CQRS 查询侧 DTO）。
 *
 * 注意它**不再提供 {@code from(Order)} 工厂**：
 * 读模型的 DTO 一旦依赖聚合，就会出现"为了出一个列表项而加载整单聚合"的写法，
 * 查询侧也就失去了独立演进（换读库 / ES / 投影表）的可能。
 *
 * 现在的构造入口只有一个：基础设施层的读侧实现（{@code JdbcOrderSummaries}），
 * 由它用一条 SQL 直接产出。
 */
public record OrderSummaryDTO(String orderId, String status, String statusDesc,
                              String totalAmount, int itemCount, Instant createdAt) {
}
