package com.example.dddecommerce.domain.order;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 订单仓储（Repository）—— 接口定义在领域层，实现藏在基础设施层。
 *
 * DDD 要点（依赖倒置）：
 * 1. 领域层声明"我需要什么持久化能力"，基础设施层回答"我怎么做到"；
 * 2. 仓储以【聚合】为存取单位（整存整取 Order，而不是单独存 OrderItem）；
 * 3. 领域层只依赖本接口，可随时替换为 JPA/Mongo/内存实现而不影响领域逻辑。
 */
public interface OrderRepository {

    /** 以聚合为单位整体保存。 */
    void save(Order order);

    Optional<Order> find(OrderId id);

    Optional<Order> findForUpdate(OrderId id);

    List<OrderId> findUnpaidCreatedBy(Instant cutoff, int limit);

    List<Order> findByCustomer(String customerId);

    long countByCustomerAndStatuses(String customerId, List<OrderStatus> statuses);
}
