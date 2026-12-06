package com.example.dddecommerce.domain.payment.gateway;

import com.example.dddecommerce.domain.shared.model.Money;
import com.example.dddecommerce.domain.payment.PaymentChannel;

/**
 * 支付网关请求模型（领域层定义的端口模型）。
 * 这是领域层"自己的语言"，与第三方支付渠道的报文无关——
 * 报文翻译是基础设施层防腐层（Adapter）的职责。
 */
public record PaymentGatewayRequest(String paymentNo, Money amount, PaymentChannel channel, String subject) {
}
