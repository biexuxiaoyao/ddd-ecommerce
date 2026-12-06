package com.example.dddecommerce.domain.payment.event;

import com.example.dddecommerce.domain.shared.event.AbstractDomainEvent;
import com.example.dddecommerce.domain.shared.model.Money;
import lombok.Getter;

import java.time.Instant;

/** 退款成功事件。 */
@Getter
public class PaymentRefundedEvent extends AbstractDomainEvent {

    private final String orderId;
    private final String paymentNo;
    private final Money amount;
    private final Instant refundedAt;

    public PaymentRefundedEvent(String orderId, String paymentNo, Money amount, Instant refundedAt) {
        this.orderId = orderId;
        this.paymentNo = paymentNo;
        this.amount = amount;
        this.refundedAt = refundedAt;
    }
}
