package com.example.dddecommerce.infrastructure.persistence.po;

import com.example.dddecommerce.domain.payment.PaymentChannel;
import com.example.dddecommerce.domain.payment.PaymentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/** 支付单持久化对象。 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "t_payment")
public class PaymentPO {

    @Id
    @Column(name = "payment_no", length = 32)
    private String paymentNo;

    @Column(name = "order_id", length = 32)
    private String orderId;

    @Column(name = "amount", precision = 14, scale = 4)
    private BigDecimal amount;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency = "CNY";

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", length = 20)
    private PaymentChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20)
    private PaymentStatus status;

    @Column(name = "third_party_txn_no", length = 64)
    private String thirdPartyTxnNo;

    @Column(name = "refund_txn_no", length = 64)
    private String refundTxnNo;

    private Instant paidAt;
    private Instant refundedAt;
    private Instant dispatchAfter;

    @Column(name = "pay_trace_id", length = 32)
    private String payTraceId;

    @Column(name = "refund_trace_id", length = 32)
    private String refundTraceId;

    private Instant refundRequestedAt;
}
