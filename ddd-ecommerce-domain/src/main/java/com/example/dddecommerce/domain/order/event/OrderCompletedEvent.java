package com.example.dddecommerce.domain.order.event;

import com.example.dddecommerce.domain.shared.event.AbstractDomainEvent;
import lombok.Getter;

import java.time.Instant;

/** 订单已完成事件（示例保留：评价/积分上下文可订阅）。 */
@Getter
public class OrderCompletedEvent extends AbstractDomainEvent {

    private final String orderId;
    private final Instant completedAt;

    public OrderCompletedEvent(String orderId, Instant completedAt) {
        this.orderId = orderId;
        this.completedAt = completedAt;
    }
}
