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
        // 显式判空：不要靠 catch NullPointerException 来兜底。
        // 用异常做流程控制会把"参数没传"和"值不认识"两类问题混成一种，
        // 而且 NPE 可能来自 valueOf 内部，掩盖真实原因。
        if (name == null || name.isBlank()) {
            throw new DomainException("不支持的支付渠道: " + name);
        }
        try {
            return PaymentChannel.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new DomainException("不支持的支付渠道: " + name);
        }
    }
}
