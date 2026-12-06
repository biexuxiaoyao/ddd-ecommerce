package com.example.dddecommerce.domain.payment.gateway;

/** 支付网关响应模型。 */
public record PaymentGatewayResponse(boolean success, String transactionNo, String message) {

    public static PaymentGatewayResponse success(String transactionNo) {
        return new PaymentGatewayResponse(true, transactionNo, "成功");
    }

    public static PaymentGatewayResponse failure(String message) {
        return new PaymentGatewayResponse(false, null, message);
    }
}
