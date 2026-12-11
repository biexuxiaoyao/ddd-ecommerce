package com.example.dddecommerce.application.order.dto;

import com.example.dddecommerce.domain.order.Order;

import java.time.Instant;
import java.util.List;

/** 订单详情查询结果。 */
public record OrderDetailDTO(String orderId, String customerId, String status, String statusDesc,
                             List<OrderItemDTO> items, String totalAmount, String shippingAddress,
                             Instant createdAt, Instant paidAt, Instant cancelledAt, String cancelReason,
                             String currency, long totalAmountMinor) {

    /** 防御性拷贝，理由同 CartDTO。 */
    public OrderDetailDTO {
        items = items == null ? null : List.copyOf(items);
    }

    public static OrderDetailDTO from(Order order) {
        return new OrderDetailDTO(
                order.getId().value(),
                order.getCustomerId(),
                order.getStatus().name(),
                order.getStatus().getDescription(),
                order.getItems().stream().map(OrderItemDTO::from).toList(),
                order.getTotalAmount().toString(),
                order.getShippingAddress().fullAddress(),
                order.getCreatedAt(),
                order.getPaidAt(),
                order.getCancelledAt(),
                order.getCancelReason(),
                order.getTotalAmount().currencyCode(),
                order.getTotalAmount().minorUnits());
    }
}
