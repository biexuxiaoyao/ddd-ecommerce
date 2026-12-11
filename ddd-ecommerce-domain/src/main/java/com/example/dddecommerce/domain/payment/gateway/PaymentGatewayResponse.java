package com.example.dddecommerce.domain.payment.gateway;

import com.example.dddecommerce.domain.payment.PaymentChannel;
import com.example.dddecommerce.domain.shared.model.Money;

/** 支付网关响应模型。 */
public record PaymentGatewayResponse(boolean success, String transactionNo, String message,
                                     String paymentNo, Money amount, PaymentChannel channel) {

    public static PaymentGatewayResponse success(String transactionNo, String paymentNo, Money amount, PaymentChannel channel) {
        return new PaymentGatewayResponse(true, transactionNo, "成功", paymentNo, amount, channel);
    }

    public static PaymentGatewayResponse failure(String message) {
        return new PaymentGatewayResponse(false, null, message, null, null, null);
    }

    public boolean confirms(String expectedPayment, Money expectedAmount, PaymentChannel expectedChannel) {
        return success && transactionNo != null && !transactionNo.isBlank() && transactionNo.length() <= 64
                && expectedPayment.equals(paymentNo) && expectedAmount.equals(amount) && expectedChannel == channel;
    }
}
