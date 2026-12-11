package com.example.dddecommerce.domain.order.event;

import com.example.dddecommerce.domain.order.OrderItemData;
import com.example.dddecommerce.domain.shared.event.AbstractDomainEvent;
import com.example.dddecommerce.domain.shared.model.Money;
import lombok.Getter;

import java.time.Instant;
import java.util.List;

/** 订单已创建事件（事实）：库存上下文据此锁定库存。 */
@Getter
public class OrderCreatedEvent extends AbstractDomainEvent {

    private final String orderId;
    private final String customerId;
    private final List<OrderItemData> items;
    private final Money totalAmount;
    private final Instant createdAt;

    public OrderCreatedEvent(String orderId, String customerId, List<OrderItemData> items,
                             Money totalAmount, Instant createdAt) {
        this.orderId = orderId;
        this.customerId = customerId;
        // 防御性拷贝：事件是"已发生的事实"，必须对其他上下文只读。
        // 直接持有调用方传入的 List，订阅方一个 add/clear 就能篡改事实。
        this.items = List.copyOf(items);
        this.totalAmount = totalAmount;
        this.createdAt = createdAt;
    }
}
