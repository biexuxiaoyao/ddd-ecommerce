package com.example.dddecommerce.domain.shared.event;

import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/** 领域事件基类：统一携带事件 ID 与发生时间。 */
@Getter
public abstract class AbstractDomainEvent implements DomainEvent {

    private final UUID eventId;
    private final Instant occurredOn;

    protected AbstractDomainEvent() {
        this.eventId = UUID.randomUUID();
        this.occurredOn = Instant.now();
    }
}
