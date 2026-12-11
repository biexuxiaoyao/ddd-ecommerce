package com.example.dddecommerce.domain.order.event;

import com.example.dddecommerce.domain.order.OrderItemData;
import com.example.dddecommerce.domain.shared.event.AbstractDomainEvent;
import com.example.dddecommerce.domain.shared.model.Money;
import lombok.Getter;

import java.time.Instant;
import java.util.List;

/** 订单已支付事件：库存上下文据此把"锁定库存"转为"扣减库存"。 */
@Getter
public class OrderPaidEvent extends AbstractDomainEvent {

    private final String orderId;
    private final Money totalAmount;
    private final Instant paidAt;
    private final List<OrderItemData> items;

    public OrderPaidEvent(String orderId, Money totalAmount, Instant paidAt, List<OrderItemData> items) {
        this.orderId = orderId;
        this.totalAmount = totalAmount;
        this.paidAt = paidAt;
        // 防御性拷贝，理由同 OrderCreatedEvent
        this.items = List.copyOf(items);
    }
}
