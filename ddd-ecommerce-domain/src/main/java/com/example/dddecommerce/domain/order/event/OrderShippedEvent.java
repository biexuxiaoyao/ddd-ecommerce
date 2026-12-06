package com.example.dddecommerce.domain.order.event;

import com.example.dddecommerce.domain.shared.event.AbstractDomainEvent;
import lombok.Getter;

import java.time.Instant;

/** 订单已发货事件（示例保留：物流上下文可订阅）。 */
@Getter
public class OrderShippedEvent extends AbstractDomainEvent {

    private final String orderId;
    private final Instant shippedAt;

    public OrderShippedEvent(String orderId, Instant shippedAt) {
        this.orderId = orderId;
        this.shippedAt = shippedAt;
    }
}
