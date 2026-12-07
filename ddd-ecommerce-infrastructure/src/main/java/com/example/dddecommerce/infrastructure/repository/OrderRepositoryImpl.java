package com.example.dddecommerce.infrastructure.repository;

import com.example.dddecommerce.domain.order.Order;
import com.example.dddecommerce.domain.order.OrderId;
import com.example.dddecommerce.domain.order.OrderRepository;
import com.example.dddecommerce.domain.order.OrderStatus;
import com.example.dddecommerce.infrastructure.persistence.converter.OrderConverter;
import com.example.dddecommerce.infrastructure.persistence.jpa.OrderJpaRepository;
import com.example.dddecommerce.infrastructure.persistence.po.OrderPO;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 订单仓储实现——领域接口 OrderRepository 的 JPA 落地。
 *
 * DDD 要点：
 * 1. 仓储对上以【聚合】为单位整存整取，内部完成 聚合↔PO 的转换；
 * 2. 领域层只依赖接口，此实现可整体替换（换 MyBatis/Mongo 不改领域层一行代码）。
 */
@Repository
@RequiredArgsConstructor
public class OrderRepositoryImpl implements OrderRepository {

    private final OrderJpaRepository jpa;

    @Override
    public void save(Order order) {
        OrderPO po = jpa.findById(order.getId().value()).orElse(null);
        if (po == null) {
            jpa.save(OrderConverter.toPO(order));
        } else {
            // 已存在：更新既有 PO（保持 JPA 对子表集合的追踪）
            OrderConverter.copy(order, po);
            jpa.save(po);
        }
    }

    @Override
    public Optional<Order> find(OrderId id) {
        return jpa.findById(id.value()).map(OrderConverter::toAggregate);
    }

    @Override
    public Optional<Order> findForUpdate(OrderId id) {
        return jpa.findForUpdate(id.value()).map(OrderConverter::toAggregate);
    }

    @Override
    public List<OrderId> findUnpaidCreatedBy(Instant cutoff, int limit) {
        return jpa.findIdsCreatedBy(OrderStatus.CREATED, cutoff, PageRequest.of(0, limit)).stream()
                .map(OrderId::of).toList();
    }

    @Override
    public List<Order> findByCustomer(String customerId) {
        return jpa.findByCustomerIdOrderByCreatedAtDesc(customerId).stream()
                .map(OrderConverter::toAggregate).toList();
    }

    @Override
    public long countByCustomerAndStatuses(String customerId, List<OrderStatus> statuses) {
        return jpa.countByCustomerIdAndStatusIn(customerId, statuses);
    }
}
