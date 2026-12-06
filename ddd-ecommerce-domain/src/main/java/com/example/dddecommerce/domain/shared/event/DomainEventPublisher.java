package com.example.dddecommerce.domain.shared.event;

import java.util.List;

/**
 * 领域事件发布器端口（接口在领域层，实现在基础设施层）—— 依赖倒置（DIP）。
 * 领域层不关心事件走的是 Spring 进程内事件、MQ 还是事件总线。
 */
public interface DomainEventPublisher {

    void publish(DomainEvent event);

    default void publishAll(List<DomainEvent> events) {
        events.forEach(this::publish);
    }
}
