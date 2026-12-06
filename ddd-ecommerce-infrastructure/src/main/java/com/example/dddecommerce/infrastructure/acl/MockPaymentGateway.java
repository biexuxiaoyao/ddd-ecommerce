package com.example.dddecommerce.infrastructure.acl;

import com.example.dddecommerce.domain.payment.gateway.PaymentGateway;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayRequest;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayResponse;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 支付网关防腐层适配器（模拟第三方支付渠道：支付宝/微信的本地 Mock）。
 *
 * DDD 要点：真实场景中，这里会调用支付宝 SDK、组装第三方报文、翻译错误码——
 * 所有"外部世界的脏活"都被隔离在本类之内，领域层只见干净的 PaymentGateway 接口。
 */
@Component
public class MockPaymentGateway implements PaymentGateway {

    @Override
    public PaymentGatewayResponse pay(PaymentGatewayRequest request) {
        // 模拟调用第三方渠道：真实实现 = HTTP/RPC 调用 + 报文转换 + 错误码翻译
        String txnNo = "MOCK-TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return PaymentGatewayResponse.success(txnNo);
    }

    @Override
    public PaymentGatewayResponse refund(PaymentGatewayRequest request) {
        String refundNo = "MOCK-REFUND-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return PaymentGatewayResponse.success(refundNo);
    }
}
