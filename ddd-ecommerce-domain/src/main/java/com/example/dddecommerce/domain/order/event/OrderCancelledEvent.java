package com.example.dddecommerce.domain.order.event;

import com.example.dddecommerce.domain.order.OrderItemData;
import com.example.dddecommerce.domain.shared.event.AbstractDomainEvent;
import lombok.Getter;

import java.util.List;

/** 订单已取消事件：库存上下文据此释放库存、支付上下文据此发起退款（补偿/逆向流程）。 */
@Getter
public class OrderCancelledEvent extends AbstractDomainEvent {

    private final String orderId;
    private final String customerId;
    private final String reason;
    private final List<OrderItemData> items;

    public OrderCancelledEvent(String orderId, String customerId, String reason, List<OrderItemData> items) {
        this.orderId = orderId;
        this.customerId = customerId;
        this.reason = reason;
        // 防御性拷贝，理由同 OrderCreatedEvent
        this.items = List.copyOf(items);
    }
}
