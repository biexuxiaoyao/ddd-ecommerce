package com.example.dddecommerce.application.payment;

import com.example.dddecommerce.domain.shared.model.Money;

import java.time.Instant;

public record RefundIntent(String refundNo, String paymentNo, String orderId, long amountMinor,
                           String currency, String status, Instant requestedAt, Instant confirmedAt,
                           String lastIssue, String traceId) {

    public Money amount() {
        return Money.fromMinorUnits(amountMinor, currency);
    }

    public View view() {
        return new View(refundNo, amountMinor, currency, status, requestedAt, confirmedAt);
    }

    public record View(String refundNo, long amountMinor, String currency, String status,
                       Instant requestedAt, Instant confirmedAt) {
    }
}
