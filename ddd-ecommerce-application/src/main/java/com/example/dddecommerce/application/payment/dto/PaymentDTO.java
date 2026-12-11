package com.example.dddecommerce.application.payment.dto;

import com.example.dddecommerce.domain.payment.Payment;

/** 支付结果查询。 */
public record PaymentDTO(String paymentNo, String orderId, String status, String statusDesc,
                         String channelDesc, String amount, String thirdPartyTxnNo, String currency, long amountMinor) {

    public static PaymentDTO from(Payment payment) {
        return new PaymentDTO(payment.getId(), payment.getOrderId(),
                payment.getStatus().name(), payment.getStatus().getDescription(),
                payment.getChannel().getDescription(), payment.getAmount().toString(),
                payment.getThirdPartyTxnNo(), payment.getAmount().currencyCode(), payment.getAmount().minorUnits());
    }
}
