package com.example.dddecommerce.infrastructure.persistence.po;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/** 与退款存储的 JDBC 语句共用物理表，演示 H2 使用此映射建表。 */
@Entity
@Table(name = "t_partial_refund", uniqueConstraints = @UniqueConstraint(columnNames = {"payment_no", "request_key"}))
class PartialRefundPO {
    @Id
    @Column(length = 32)
    private String refundNo;
    @Column(length = 32)
    private String paymentNo;
    @Column(length = 32)
    private String orderId;
    @Column(length = 128)
    private String requestKey;
    private long amountMinor;
    @Column(length = 3)
    private String currency;
    @Column(length = 16)
    private String status;
    private Instant requestedAt;
    private Instant confirmedAt;
    private Instant dispatchAfter;
    @Column(length = 36)
    private String claimToken;
    @Column(length = 64)
    private String channelTxnNo;
    @Column(length = 32)
    private String lastIssue;
    @Column(length = 32)
    private String traceId;
}
