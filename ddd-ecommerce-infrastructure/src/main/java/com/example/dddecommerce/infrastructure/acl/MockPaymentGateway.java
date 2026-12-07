package com.example.dddecommerce.infrastructure.acl;

import com.example.dddecommerce.domain.payment.gateway.PaymentGateway;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayRequest;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayResponse;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** 用 JVM 内的记录模拟可按商户支付号查询的支付渠道。 */
@Component
public class MockPaymentGateway implements PaymentGateway {

    private final ConcurrentMap<String, PaymentGatewayResponse> payments = new ConcurrentHashMap<>();

    @Override
    public PaymentGatewayResponse pay(PaymentGatewayRequest request) {
        return payments.computeIfAbsent(request.paymentNo(),
                paymentNo -> PaymentGatewayResponse.success("MOCK-TXN-" + paymentNo));
    }

    @Override
    public Optional<PaymentGatewayResponse> query(PaymentGatewayRequest request) {
        return Optional.ofNullable(payments.get(request.paymentNo()));
    }

    @Override
    public PaymentGatewayResponse refund(PaymentGatewayRequest request) {
        return PaymentGatewayResponse.success("MOCK-REFUND-" + request.paymentNo());
    }
}
