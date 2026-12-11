package com.example.dddecommerce.domain.payment;

import com.example.dddecommerce.domain.shared.model.Money;

import java.util.UUID;

/** 支付单工厂：生成支付单号、组装聚合。 */
public class PaymentFactory {

    public Payment start(String orderId, Money amount, PaymentChannel channel, String traceId) {
        return new Payment("PAY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                orderId, amount, channel, traceId);
    }
}
