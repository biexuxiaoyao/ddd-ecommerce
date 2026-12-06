package com.example.dddecommerce.domain.payment.gateway;

/**
 * 支付网关端口（Port）—— 防腐层的接口声明在领域层、适配器实现在基础设施层。
 *
 * DDD 要点（依赖倒置 + 防腐层）：
 * 1. 领域层定义"我需要什么能力"（支付、退款），不关心支付宝/微信的具体 SDK；
 * 2. 基础设施层的适配器负责与第三方系统交互，并把外部模型翻译成领域模型，
 *    外部系统的字段、语义、错误码都不会渗透进领域模型。
 */
public interface PaymentGateway {

    /** 渠道支付。 */
    PaymentGatewayResponse pay(PaymentGatewayRequest request);

    /** 渠道退款。 */
    PaymentGatewayResponse refund(PaymentGatewayRequest request);
}
