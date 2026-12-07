package com.example.dddecommerce.domain.payment;

/** 支付单状态。 */
public enum PaymentStatus {

    CREATED("支付处理中"),
    SUCCESS("支付成功"),
    FAILED("支付失败"),
    REFUND_PENDING("退款处理中"),
    REFUNDED("已退款");

    private final String description;

    PaymentStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
