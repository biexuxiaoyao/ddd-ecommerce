package com.example.dddecommerce.application.inventory;

import com.example.dddecommerce.domain.inventory.InventoryDomainService;
import com.example.dddecommerce.domain.inventory.SkuQuantity;
import com.example.dddecommerce.domain.order.OrderItemData;
import com.example.dddecommerce.domain.order.event.OrderCancelledEvent;
import com.example.dddecommerce.domain.order.event.OrderCreatedEvent;
import com.example.dddecommerce.domain.order.event.OrderPaidEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 库存事件监听器：库存上下文对订单领域事件的响应（上下文映射中的"事件订阅"关系）。
 *
 * DDD 要点：
 * 1. 订单上下文并不知道库存上下文的存在，只发布事实（OrderCreated/OrderPaid/OrderCancelled）；
 * 2. 库存上下文自行决定订阅哪些事实、如何响应 —— 上下文间松耦合；
 * 3. @EventListener 为进程内同步事件（同事务）；换成 MQ 即为异步最终一致（见 README）。
 */
@Component
@RequiredArgsConstructor
public class InventoryEventHandler {

    private final InventoryDomainService inventoryDomainService;

    /** 订单已创建 → 锁定库存（同事务，库存不足则整单失败回滚 —— 强一致）。 */
    @EventListener
    @Transactional
    public void on(OrderCreatedEvent event) {
        inventoryDomainService.lockForOrder(event.getOrderId(), toRequests(event.getItems()));
    }

    /** 订单已支付 → 锁定库存转为实际扣减。 */
    @EventListener
    @Transactional
    public void on(OrderPaidEvent event) {
        inventoryDomainService.deductForOrder(event.getOrderId(), toRequests(event.getItems()));
    }

    /** 订单已取消 → 释放/回补库存（幂等）。 */
    @EventListener
    @Transactional
    public void on(OrderCancelledEvent event) {
        inventoryDomainService.releaseForOrder(event.getOrderId());
    }

    /** 把订单上下文的模型翻译成库存上下文自己的模型（上下文间模型隔离）。 */
    private List<SkuQuantity> toRequests(List<OrderItemData> items) {
        return items.stream()
                .map(item -> new SkuQuantity(item.skuId(), item.quantity().value()))
                .toList();
    }
}
