package com.example.dddecommerce.application.order.dto;

import com.example.dddecommerce.domain.order.Order;

import java.time.Instant;

/** 订单列表项查询结果。 */
public record OrderSummaryDTO(String orderId, String status, String statusDesc,
                              String totalAmount, int itemCount, Instant createdAt) {

    public static OrderSummaryDTO from(Order order) {
        return new OrderSummaryDTO(order.getId().value(),
                order.getStatus().name(), order.getStatus().getDescription(),
                order.getTotalAmount().toString(), order.getItems().size(), order.getCreatedAt());
    }
}
