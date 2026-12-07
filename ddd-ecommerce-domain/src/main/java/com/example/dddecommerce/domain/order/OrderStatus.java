package com.example.dddecommerce.domain.order;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * 订单状态枚举 + 状态机。
 *
 * DDD 要点：
 * 状态流转规则（哪个状态可以到哪个状态）是领域知识，
 * 用【枚举内置状态机】集中表达，杜绝散落在各处的 status == "xxx" 判断。
 */
public enum OrderStatus {

    CREATED("待支付"),
    PAYMENT_PENDING("支付处理中"),
    PAID("已支付"),
    SHIPPED("已发货"),
    COMPLETED("已完成"),
    CANCELLED("已取消");

    private static final Map<OrderStatus, Set<OrderStatus>> TRANSITIONS;

    static {
        Map<OrderStatus, Set<OrderStatus>> map = new EnumMap<>(OrderStatus.class);
        map.put(CREATED, EnumSet.of(PAYMENT_PENDING, PAID, CANCELLED));
        map.put(PAYMENT_PENDING, EnumSet.of(CREATED, PAID));
        map.put(PAID, EnumSet.of(SHIPPED, CANCELLED));
        map.put(SHIPPED, EnumSet.of(COMPLETED));
        map.put(COMPLETED, EnumSet.noneOf(OrderStatus.class));
        map.put(CANCELLED, EnumSet.noneOf(OrderStatus.class));
        TRANSITIONS = Collections.unmodifiableMap(map);
    }

    private final String description;

    OrderStatus(String description) {
        this.description = description;
    }

    /** 状态机：当前状态是否允许流转到目标状态。 */
    public boolean canTransitionTo(OrderStatus target) {
        return TRANSITIONS.get(this).contains(target);
    }

    public String getDescription() {
        return description;
    }
}
