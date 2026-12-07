package com.example.dddecommerce.infrastructure.persistence.converter;

import com.example.dddecommerce.domain.payment.Payment;
import com.example.dddecommerce.domain.shared.model.Money;
import com.example.dddecommerce.infrastructure.persistence.po.PaymentPO;

/** 支付单聚合 ↔ 支付单 PO 转换器（纯标量）。 */
public final class PaymentConverter {

    private PaymentConverter() {
    }

    public static PaymentPO toPO(Payment payment) {
        PaymentPO po = new PaymentPO();
        po.setPaymentNo(payment.getId());
        copyScalars(payment, po);
        return po;
    }

    public static void copy(Payment source, PaymentPO target) {
        copyScalars(source, target);
    }

    public static Payment toAggregate(PaymentPO po) {
        return Payment.reconstitute(po.getPaymentNo(), po.getOrderId(), Money.of(po.getAmount()),
                po.getChannel(), po.getStatus(), po.getThirdPartyTxnNo(), po.getRefundTxnNo(),
                po.getPaidAt(), po.getRefundedAt(), po.getDispatchAfter());
    }

    private static void copyScalars(Payment payment, PaymentPO po) {
        po.setOrderId(payment.getOrderId());
        po.setAmount(payment.getAmount().amount());
        po.setChannel(payment.getChannel());
        po.setStatus(payment.getStatus());
        po.setThirdPartyTxnNo(payment.getThirdPartyTxnNo());
        po.setRefundTxnNo(payment.getRefundTxnNo());
        po.setPaidAt(payment.getPaidAt());
        po.setRefundedAt(payment.getRefundedAt());
        po.setDispatchAfter(payment.getDispatchAfter());
    }
}
