package com.example.dddecommerce.domain.payment;

import com.example.dddecommerce.domain.shared.AggregateRoot;
import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.model.Money;
import com.example.dddecommerce.domain.payment.event.PaymentRefundedEvent;
import com.example.dddecommerce.domain.payment.event.PaymentSucceededEvent;
import lombok.Getter;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * 支付单聚合根（通用域上下文）。
 *
 * DDD 要点：
 * 1. 支付上下文只引用订单的原始 ID（String orderId），不引用 Order 聚合——
 *    聚合间只通过 ID 关联；
 * 2. 与外部支付渠道（支付宝/微信）的一切交互经 PaymentGateway 防腐层，
 *    外部报文模型绝不进入领域层；
 * 3. 支付成功/退款成功以领域事件通知订单上下文（事件驱动的跨上下文协作）。
 */
@Getter
public class Payment extends AggregateRoot<String> {

    /** 聚合标识 = 支付单号 */
    private final String paymentNo;
    /** 关联订单（仅保留原始标识） */
    private final String orderId;
    private final Money amount;
    private final PaymentChannel channel;
    private final String payTraceId;
    private PaymentStatus status;
    private String thirdPartyTxnNo;
    private String refundTxnNo;
    private Instant paidAt;
    private Instant refundedAt;
    private Instant refundRequestedAt;
    private String refundTraceId;
    private Instant dispatchAfter;

    Payment(String paymentNo, String orderId, Money amount, PaymentChannel channel, String payTraceId) {
        Objects.requireNonNull(paymentNo, "支付单号不能为空");
        Objects.requireNonNull(orderId, "订单ID不能为空");
        Objects.requireNonNull(amount, "支付金额不能为空");
        Objects.requireNonNull(channel, "支付渠道不能为空");
        this.paymentNo = paymentNo;
        this.orderId = orderId;
        this.amount = amount;
        this.channel = channel;
        this.payTraceId = payTraceId;
        this.status = PaymentStatus.CREATED;
    }

    /** 仅供基础设施层重建聚合使用。 */
    public static Payment reconstitute(String paymentNo, String orderId, Money amount,
                                       PaymentChannel channel, PaymentStatus status,
                                       String thirdPartyTxnNo, String refundTxnNo, Instant paidAt,
                                       Instant refundedAt, Instant dispatchAfter, String payTraceId,
                                       Instant refundRequestedAt, String refundTraceId) {
        Payment payment = new Payment(paymentNo, orderId, amount, channel, payTraceId);
        payment.status = status;
        payment.thirdPartyTxnNo = thirdPartyTxnNo;
        payment.refundTxnNo = refundTxnNo;
        payment.paidAt = paidAt;
        payment.refundedAt = refundedAt;
        payment.dispatchAfter = dispatchAfter;
        payment.refundRequestedAt = refundRequestedAt;
        payment.refundTraceId = refundTraceId;
        return payment;
    }

    /** 为同一支付号申请一次限时派发资格。 */
    public boolean claimDispatch(Instant now, Duration lease) {
        if ((status != PaymentStatus.CREATED && status != PaymentStatus.REFUND_PENDING)
                || (dispatchAfter != null && dispatchAfter.isAfter(now))) {
            return false;
        }
        dispatchAfter = now.plus(lease);
        return true;
    }

    /** 渠道返回成功 → 支付成功，注册支付成功事件。 */
    public void markSuccess(String thirdPartyTxnNo) {
        assertStatusIs(PaymentStatus.CREATED, "只有待支付的支付单可以标记支付成功");
        this.status = PaymentStatus.SUCCESS;
        this.dispatchAfter = null;
        this.thirdPartyTxnNo = thirdPartyTxnNo;
        this.paidAt = Instant.now();
        registerEvent(new PaymentSucceededEvent(orderId, paymentNo, amount, paidAt));
    }

    /** 渠道返回失败。 */
    public void markFailed(String reason) {
        assertStatusIs(PaymentStatus.CREATED, "只有待支付的支付单可以标记支付失败");
        this.status = PaymentStatus.FAILED;
        this.dispatchAfter = null;
        this.thirdPartyTxnNo = reason;
    }

    /** 取消订单的事务内保存退款意图。 */
    public void requestRefund(Instant requestedAt, String traceId) {
        assertStatusIs(PaymentStatus.SUCCESS, "只有支付成功的支付单可以申请退款");
        this.refundRequestedAt = Objects.requireNonNull(requestedAt);
        this.status = PaymentStatus.REFUND_PENDING;
        this.refundTraceId = traceId;
        this.dispatchAfter = null;
    }

    public void markRefunded(String refundTxnNo) {
        assertStatusIs(PaymentStatus.REFUND_PENDING, "只有退款中的支付单可以确认退款");
        this.status = PaymentStatus.REFUNDED;
        this.dispatchAfter = null;
        this.refundTxnNo = refundTxnNo;
        this.refundedAt = Instant.now();
        registerEvent(new PaymentRefundedEvent(orderId, paymentNo, amount, refundedAt));
    }

    private void assertStatusIs(PaymentStatus expected, String message) {
        if (status != expected) {
            throw new DomainException("支付单[" + paymentNo + "]状态为[" + status.getDescription() + "]：" + message);
        }
    }

    @Override
    public String getId() {
        return paymentNo;
    }
}
