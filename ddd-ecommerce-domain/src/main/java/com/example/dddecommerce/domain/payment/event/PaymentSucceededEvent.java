package com.example.dddecommerce.domain.payment.event;

import com.example.dddecommerce.domain.shared.event.AbstractDomainEvent;
import com.example.dddecommerce.domain.shared.model.Money;
import lombok.Getter;

import java.time.Instant;

/** 支付成功事件：订单上下文据此把订单置为已支付。 */
@Getter
public class PaymentSucceededEvent extends AbstractDomainEvent {

    private final String orderId;
    private final String paymentNo;
    private final Money amount;
    private final Instant paidAt;

    public PaymentSucceededEvent(String orderId, String paymentNo, Money amount, Instant paidAt) {
        this.orderId = orderId;
        this.paymentNo = paymentNo;
        this.amount = amount;
        this.paidAt = paidAt;
    }
}
