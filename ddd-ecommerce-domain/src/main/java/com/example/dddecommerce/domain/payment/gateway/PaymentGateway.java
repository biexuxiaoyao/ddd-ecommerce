package com.example.dddecommerce.domain.payment.gateway;

import java.util.Optional;

/**
 * 支付网关端口（Port）—— 防腐层的接口声明在领域层、适配器实现在基础设施层。
 *
 * DDD 要点（依赖倒置 + 防腐层）：
 * 1. 领域层定义"我需要什么能力"（支付、退款），不关心支付宝/微信的具体 SDK；
 * 2. 基础设施层的适配器负责与第三方系统交互，并把外部模型翻译成领域模型，
 *    外部系统的字段、语义、错误码都不会渗透进领域模型。
 */
public interface PaymentGateway {

    /**
     * 渠道支付。适配器必须把 paymentNo 作为跨进程、跨重试的渠道幂等键传递。
     * 同一支付号的重复请求复用原渠道结果。
     */
    PaymentGatewayResponse pay(PaymentGatewayRequest request);

    /** 查询已明确的渠道结果。查无终态返回空，查询本身超时抛出 PaymentResultUnknownException。 */
    Optional<PaymentGatewayResponse> query(PaymentGatewayRequest request);

    /** 同一支付号的退款重试必须复用原退款结果。 */
    PaymentGatewayResponse refund(PaymentGatewayRequest request);

    default PaymentGatewayResponse refundPart(PaymentGatewayRequest request, String refundNo) {
        throw new PaymentResultUnknownException("渠道不支持部分退款");
    }

    default Optional<PaymentGatewayResponse> queryRefund(PaymentGatewayRequest request, String refundNo) {
        throw new PaymentResultUnknownException("渠道不支持查询部分退款");
    }
}
