package com.example.dddecommerce.infrastructure.acl;

import com.example.dddecommerce.domain.payment.gateway.PaymentGateway;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayRequest;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** 用 JVM 内的记录模拟可按商户支付号查询的支付渠道。 */
@Component
@ConditionalOnProperty(name = "app.payment.gateway", havingValue = "mock", matchIfMissing = true)
public class MockPaymentGateway implements PaymentGateway {

    private final ConcurrentMap<String, PaymentGatewayResponse> payments = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, PaymentGatewayResponse> refunds = new ConcurrentHashMap<>();

    @Override
    public PaymentGatewayResponse pay(PaymentGatewayRequest request) {
        return payments.computeIfAbsent(request.paymentNo(),
                paymentNo -> PaymentGatewayResponse.success("MOCK-TXN-" + paymentNo, paymentNo, request.amount(), request.channel()));
    }

    @Override
    public Optional<PaymentGatewayResponse> query(PaymentGatewayRequest request) {
        return Optional.ofNullable(payments.get(request.paymentNo()));
    }

    @Override
    public PaymentGatewayResponse refund(PaymentGatewayRequest request) {
        return PaymentGatewayResponse.success("MOCK-REFUND-" + request.paymentNo(), request.paymentNo(),
                request.amount(), request.channel());
    }

    @Override
    public PaymentGatewayResponse refundPart(PaymentGatewayRequest request, String refundNo) {
        return refunds.computeIfAbsent(refundNo, key -> PaymentGatewayResponse.success(
                "MOCK-PART-" + key, request.paymentNo(), request.amount(), request.channel()));
    }

    @Override
    public Optional<PaymentGatewayResponse> queryRefund(PaymentGatewayRequest request, String refundNo) {
        return Optional.ofNullable(refunds.get(refundNo));
    }
}
