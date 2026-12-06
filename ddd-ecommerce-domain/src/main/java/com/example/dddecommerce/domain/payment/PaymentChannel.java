package com.example.dddecommerce.domain.payment;

import com.example.dddecommerce.domain.shared.DomainException;

/** 支付渠道。 */
public enum PaymentChannel {

    ALIPAY("支付宝"),
    WECHAT_PAY("微信支付"),
    UNION_PAY("云闪付");

    private final String description;

    PaymentChannel(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    public static PaymentChannel of(String name) {
        try {
            return PaymentChannel.valueOf(name);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new DomainException("不支持的支付渠道: " + name);
        }
    }
}
