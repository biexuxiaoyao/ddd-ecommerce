package com.example.dddecommerce.application.order;

import com.example.dddecommerce.application.order.dto.OrderSummaryDTO;

import java.util.List;

/**
 * 订单列表的**读侧端口**（CQRS 的 Q 侧）。
 *
 * 为什么不走 {@code OrderRepository}：
 * 列表页只需要「订单号 + 状态 + 总额 + 明细条数 + 创建时间」这几个字段，
 * 但走聚合仓储会把整单（含全部订单项、地址、金额明细）全部加载并转换成领域对象，
 * 再丢弃 90% 的数据。数据量一大，这部分浪费会直接压到数据库和 GC 上。
 *
 * 读侧端口的设计要点：
 * 1. 返回的是 DTO，不是聚合 —— 查询侧不参与业务规则；
 * 2. 实现放在基础设施层，可以直接用 SQL / 投影查询，也可以换成读库或 ES；
 * 3. 应用层只依赖这个接口，因此「读模型换实现」不需要动业务代码。
 */
public interface OrderSummaries {

    /**
     * 按买家列出订单摘要，按创建时间倒序。
     *
     * @param customerId 买家 ID
     * @return 订单摘要列表，没有订单时返回空列表
     */
    List<OrderSummaryDTO> listByCustomer(String customerId);
}
