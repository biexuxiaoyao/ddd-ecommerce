package com.example.dddecommerce.domain.order;

import com.example.dddecommerce.domain.shared.DomainException;

import java.util.Objects;
import java.util.UUID;

/**
 * 订单标识值对象：用类型化的 ID 取代裸 String，
 * 避免把"订单号"误传给"用户ID"这类低级错误（让非法状态无法编译通过）。
 */
public record OrderId(String value) {

    public OrderId {
        Objects.requireNonNull(value, "订单ID不能为空");
        if (value.isBlank()) {
            throw new DomainException("订单ID不能为空白");
        }
    }

    public static OrderId generate() {
        return new OrderId("ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
    }

    public static OrderId of(String value) {
        return new OrderId(value);
    }
}
