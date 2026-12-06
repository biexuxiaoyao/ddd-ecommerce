package com.example.dddecommerce.domain.shared;

import com.example.dddecommerce.domain.shared.event.DomainEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 聚合根（Aggregate Root）基类。
 *
 * DDD 要点：
 * 1. 聚合根是聚合对外的唯一入口，外部只能通过聚合根方法修改聚合内对象；
 * 2. 聚合是【事务一致性边界】——一个事务只修改一个聚合；
 * 3. 聚合内部收集领域事件，由应用层在持久化成功后统一发布（pull 模式），
 *    保证"先落库、后发事件"的可靠性。
 */
public abstract class AggregateRoot<ID> extends Entity<ID> {

    private final List<DomainEvent> domainEvents = new ArrayList<>();

    /** 聚合内部方法在状态变更时注册领域事件。 */
    protected void registerEvent(DomainEvent event) {
        this.domainEvents.add(event);
    }

    /**
     * 取出并清空事件列表（由应用层在保存聚合后统一发布）。
     * pull 模式保证同一事件不会被重复发布。
     */
    public List<DomainEvent> pullDomainEvents() {
        List<DomainEvent> events = new ArrayList<>(domainEvents);
        domainEvents.clear();
        return Collections.unmodifiableList(events);
    }
}
