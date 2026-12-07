package com.example.dddecommerce.infrastructure.event;

import com.example.dddecommerce.domain.shared.event.DomainEvent;
import com.example.dddecommerce.domain.shared.event.DomainEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * 领域事件发布器的 Spring 实现。
 *
 * DDD 要点（依赖倒置）：
 * 领域层只声明 DomainEventPublisher 接口；本适配器把事件交给 Spring 事件总线，
 * 由应用层的 @EventListener 完成消费。
 * 若演进为微服务，只需提供一个新的实现（发 MQ/事件总线），领域层零改动。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SpringDomainEventPublisher implements DomainEventPublisher {

    private final ApplicationEventPublisher applicationEventPublisher;

    @Override
    public void publish(DomainEvent event) {
        log.debug("发布领域事件 eventType={} eventId={}", event.getClass().getSimpleName(), event.getEventId());
        applicationEventPublisher.publishEvent(event);
    }
}
