package com.example.dddecommerce.domain.payment.gateway;

/** 无法确认渠道是否已扣款，例如发送后读取响应超时。 */
public class PaymentResultUnknownException extends RuntimeException {

    public PaymentResultUnknownException(String message) {
        super(message);
    }

    public PaymentResultUnknownException(String message, Throwable cause) {
        super(message, cause);
    }
}
