package com.example.dddecommerce.domain.shared.event;

import java.time.Instant;
import java.util.UUID;

/**
 * 领域事件接口：领域内已发生的事实的命名。
 * 事件是不可变的，事件名使用过去式（OrderCreated、PaymentSucceeded）。
 */
public interface DomainEvent {

    UUID getEventId();

    Instant getOccurredOn();
}
