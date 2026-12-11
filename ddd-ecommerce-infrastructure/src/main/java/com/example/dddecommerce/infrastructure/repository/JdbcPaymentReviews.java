package com.example.dddecommerce.infrastructure.repository;

import com.example.dddecommerce.application.payment.PaymentReviews;
import com.example.dddecommerce.domain.payment.Payment;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;

/** 在支付确认的订单行锁内维护同一支付号和操作的差异记录。 */
@Repository
@RequiredArgsConstructor
class JdbcPaymentReviews implements PaymentReviews {

    private final JdbcClient jdbc;

    @Override
    public void record(Payment payment, String operation, PaymentGatewayResponse receipt, Instant now) {
        String id = payment.getId() + ":" + operation;
        var amount = receipt.amount();
        int count = jdbc.sql("""
                UPDATE t_payment_review SET observed_amount = :amount, observed_currency = :currency,
                    last_seen_at = :seen, resolved_at = NULL WHERE review_id = :id
                """).param("amount", amount == null ? null : amount.amount())
                .param("currency", amount == null ? null : amount.currencyCode())
                .param("seen", Timestamp.from(now)).param("id", id).update();
        if (count == 0) {
            jdbc.sql("""
                    INSERT INTO t_payment_review
                      (review_id, payment_no, operation, expected_amount, expected_currency,
                       observed_amount, observed_currency, first_seen_at, last_seen_at)
                    VALUES (:id, :payment, :operation, :expected, :unit, :observed, :observedUnit, :seen, :seen)
                    """).param("id", id).param("payment", payment.getId()).param("operation", operation)
                    .param("expected", payment.getAmount().amount()).param("unit", payment.getAmount().currencyCode())
                    .param("observed", amount == null ? null : amount.amount())
                    .param("observedUnit", amount == null ? null : amount.currencyCode())
                    .param("seen", Timestamp.from(now)).update();
        }
    }

    @Override
    public boolean isOpen(String paymentNo, String operation) {
        return jdbc.sql("SELECT count(*) FROM t_payment_review WHERE review_id = ? AND resolved_at IS NULL")
                .param(paymentNo + ":" + operation).query(Integer.class).single() > 0;
    }

    @Override
    public void resolve(String paymentNo, String operation, Instant now) {
        jdbc.sql("UPDATE t_payment_review SET resolved_at = ? WHERE review_id = ? AND resolved_at IS NULL")
                .params(Timestamp.from(now), paymentNo + ":" + operation).update();
    }
}
