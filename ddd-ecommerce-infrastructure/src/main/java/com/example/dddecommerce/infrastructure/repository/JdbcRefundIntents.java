package com.example.dddecommerce.infrastructure.repository;

import com.example.dddecommerce.application.payment.RefundIntent;
import com.example.dddecommerce.application.payment.RefundIntents;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
class JdbcRefundIntents implements RefundIntents {

    private final JdbcClient jdbc;

    @Override
    public void insert(RefundIntent intent, String requestKey) {
        jdbc.sql("""
                INSERT INTO t_partial_refund
                    (refund_no, payment_no, order_id, request_key, amount_minor, currency, status, requested_at, trace_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """).params(intent.refundNo(), intent.paymentNo(), intent.orderId(), requestKey, intent.amountMinor(),
                intent.currency(), intent.status(), Timestamp.from(intent.requestedAt()), intent.traceId()).update();
    }

    @Override
    public Optional<RefundIntent> find(String paymentNo, String requestKey) {
        return jdbc.sql("SELECT * FROM t_partial_refund WHERE payment_no = ? AND request_key = ?")
                .params(paymentNo, requestKey).query(this::read).optional();
    }

    @Override
    public List<RefundIntent> forOrder(String orderId) {
        return jdbc.sql("SELECT * FROM t_partial_refund WHERE order_id = ? ORDER BY requested_at, refund_no")
                .param(orderId).query(this::read).list();
    }

    @Override
    public long reservedMinorUnits(String paymentNo) {
        return jdbc.sql("""
                SELECT COALESCE(SUM(amount_minor), 0) FROM t_partial_refund
                WHERE payment_no = ? AND status IN ('PENDING', 'SUCCEEDED')
                """).param(paymentNo).query(Long.class).single();
    }

    @Override
    public List<RefundIntent> due(Instant now) {
        return jdbc.sql("""
                SELECT * FROM t_partial_refund WHERE status = 'PENDING'
                  AND (dispatch_after IS NULL OR dispatch_after <= ?)
                ORDER BY dispatch_after ASC NULLS FIRST, refund_no LIMIT 50
                """).param(Timestamp.from(now)).query(this::read).list();
    }

    @Override
    public boolean claim(String refundNo, String token, Instant now, Instant until) {
        return jdbc.sql("""
                UPDATE t_partial_refund SET claim_token = ?, dispatch_after = ?
                WHERE refund_no = ? AND status = 'PENDING' AND (dispatch_after IS NULL OR dispatch_after <= ?)
                """).params(token, Timestamp.from(until), refundNo, Timestamp.from(now)).update() == 1;
    }

    @Override
    public boolean finish(String refundNo, String token, String status, String transactionNo, Instant now) {
        return jdbc.sql("""
                UPDATE t_partial_refund SET status = :status, confirmed_at = :now, channel_txn_no = :txn,
                    claim_token = NULL, dispatch_after = NULL, last_issue = NULL
                WHERE refund_no = :refund AND status = 'PENDING' AND claim_token = :token
                """).param("status", status).param("now", Timestamp.from(now)).param("txn", transactionNo)
                .param("refund", refundNo).param("token", token).update() == 1;
    }

    @Override
    public void issue(String refundNo, String token, String code) {
        jdbc.sql("UPDATE t_partial_refund SET last_issue = ? WHERE refund_no = ? AND claim_token = ?")
                .params(code, refundNo, token).update();
    }

    private RefundIntent read(ResultSet row, int index) throws SQLException {
        Timestamp confirmed = row.getTimestamp("confirmed_at");
        return new RefundIntent(row.getString("refund_no"), row.getString("payment_no"), row.getString("order_id"),
                row.getLong("amount_minor"), row.getString("currency"), row.getString("status"),
                row.getTimestamp("requested_at").toInstant(), confirmed == null ? null : confirmed.toInstant(),
                row.getString("last_issue"), row.getString("trace_id"));
    }
}
