package com.example.dddecommerce.application.order.dto;

import com.example.dddecommerce.domain.payment.Payment;

import java.time.Instant;

public record RefundProgressDTO(String orderId, String status, Instant requestedAt, Instant confirmedAt) {

    public static RefundProgressDTO from(Payment payment) {
        return new RefundProgressDTO(payment.getOrderId(), payment.getStatus().name(),
                payment.getRefundRequestedAt(), payment.getRefundedAt());
    }

    public static RefundProgressDTO notRequested(String orderId) {
        return new RefundProgressDTO(orderId, "NOT_REQUESTED", null, null);
    }
}
