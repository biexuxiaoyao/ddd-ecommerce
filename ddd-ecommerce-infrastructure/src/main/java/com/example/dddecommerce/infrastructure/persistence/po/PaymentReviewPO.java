package com.example.dddecommerce.infrastructure.persistence.po;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/** 技术审计记录，由 JDBC 写入。 */
@Entity
@Table(name = "t_payment_review")
class PaymentReviewPO {
    @Id
    @Column(length = 72)
    private String reviewId;
    @Column(length = 32)
    private String paymentNo;
    @Column(length = 16)
    private String operation;
    @Column(precision = 14, scale = 4)
    private BigDecimal expectedAmount;
    @Column(length = 3)
    private String expectedCurrency;
    @Column(precision = 14, scale = 4)
    private BigDecimal observedAmount;
    @Column(length = 3)
    private String observedCurrency;
    private Instant firstSeenAt;
    private Instant lastSeenAt;
    private Instant resolvedAt;
}
