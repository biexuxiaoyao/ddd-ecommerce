package com.example.paymentprovider;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

@Service
class ChannelLedger {

    private final JdbcClient jdbc;

    ChannelLedger(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    String charge(String paymentNo, BigDecimal amount, String channel, String currency) {
        String transactionNo = "SIM-TXN-" + paymentNo;
        try {
            jdbc.sql("""
                    INSERT INTO channel_payment (payment_no, amount, channel, currency, transaction_no)
                    VALUES (?, ?, ?, ?, ?)
                    """).params(paymentNo, amount, channel, currency, transactionNo).update();
        } catch (DuplicateKeyException alreadyCharged) {
            // 主键保证同一支付号只落一笔交易。重复请求取回原流水并检查业务参数。
            return matchingCharge(paymentNo, amount, channel, currency).transactionNo();
        }
        return transactionNo;
    }

    @Transactional
    public String refund(String paymentNo, BigDecimal amount, String channel, String currency) {
        lockCharge(paymentNo);
        if (partiallyRefunded(paymentNo).signum() > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "已有部分退款");
        }
        var charge = matchingCharge(paymentNo, amount, channel, currency);
        String refundNo = "SIM-REFUND-" + charge.transactionNo();
        jdbc.sql("""
                UPDATE channel_payment SET refund_transaction_no = ?, refunded_at = CURRENT_TIMESTAMP
                WHERE payment_no = ? AND refund_transaction_no IS NULL
                """).params(refundNo, paymentNo).update();
        return refundNo;
    }

    @Transactional
    public Refund refundPart(String paymentNo, String refundNo, BigDecimal amount, String channel, String currency) {
        lockCharge(paymentNo);
        var charge = find(paymentNo).orElseThrow();
        var existing = findRefund(paymentNo, refundNo);
        if (existing.isPresent()) {
            var refund = existing.orElseThrow();
            if (refund.amount().compareTo(amount) == 0
                    && refund.channel().equals(channel) && refund.currency().equals(currency)) {
                return refund;
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "退款号已绑定其他金额、币种或渠道");
        }
        if (charge.refundTransactionNo() != null || !charge.channel().equals(channel)
                || !charge.currency().equals(currency)
                || partiallyRefunded(paymentNo).add(amount).compareTo(charge.amount()) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "退款与原支付或可退余额不符");
        }
        String transaction = "SIM-PART-" + refundNo;
        jdbc.sql("""
                INSERT INTO channel_partial_refund (payment_no, refund_no, amount, currency, channel, transaction_no)
                VALUES (?, ?, ?, ?, ?, ?)
                """).params(paymentNo, refundNo, amount, currency, channel, transaction).update();
        return new Refund(amount, channel, currency, transaction);
    }

    Optional<Refund> findRefund(String paymentNo, String refundNo) {
        return jdbc.sql("""
                SELECT amount, currency, channel, transaction_no FROM channel_partial_refund
                WHERE payment_no = ? AND refund_no = ?
                """).params(paymentNo, refundNo).query((row, i) -> new Refund(
                row.getBigDecimal("amount"), row.getString("channel"), row.getString("currency"),
                row.getString("transaction_no"))).optional();
    }

    private BigDecimal partiallyRefunded(String paymentNo) {
        return jdbc.sql("SELECT COALESCE(SUM(amount), 0) FROM channel_partial_refund WHERE payment_no = ?")
                .param(paymentNo).query(BigDecimal.class).single();
    }

    List<StatementRow> statement(String channel, LocalDate date) {
        return jdbc.sql("""
                SELECT kind, reference_no, payment_no, transaction_no, amount, currency, occurred_at
                FROM (
                    SELECT 'CAPTURE' AS kind, payment_no AS reference_no, payment_no, transaction_no, amount,
                        currency, channel, captured_at AS occurred_at FROM channel_payment
                    UNION ALL
                    SELECT 'REFUND', payment_no, payment_no, refund_transaction_no, amount,
                        currency, channel, refunded_at FROM channel_payment
                    UNION ALL
                    SELECT 'PARTIAL_REFUND', refund_no, payment_no, transaction_no, amount,
                        currency, channel, refunded_at FROM channel_partial_refund
                ) AS bill
                WHERE channel = :channel AND occurred_at >= :startAt AND occurred_at < :endAt
                ORDER BY kind, reference_no LIMIT 10001
                """).param("channel", channel)
                .param("startAt", Timestamp.from(date.atStartOfDay(ZoneOffset.UTC).toInstant()))
                .param("endAt", Timestamp.from(date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()))
                .query((row, i) -> new StatementRow(row.getString("kind"), row.getString("reference_no"),
                        row.getString("payment_no"), row.getString("transaction_no"), row.getBigDecimal("amount"),
                        row.getString("currency"), row.getTimestamp("occurred_at").toInstant())).list();
    }

    private void lockCharge(String paymentNo) {
        jdbc.sql("SELECT payment_no FROM channel_payment WHERE payment_no = ? FOR UPDATE")
                .param(paymentNo).query(String.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "支付号不存在"));
    }

    Optional<Charge> find(String paymentNo) {
        return jdbc.sql("""
                SELECT amount, channel, currency, transaction_no, refund_transaction_no
                FROM channel_payment WHERE payment_no = ?
                """).param(paymentNo).query((row, i) -> new Charge(
                row.getBigDecimal("amount"), row.getString("channel"), row.getString("currency"),
                row.getString("transaction_no"), row.getString("refund_transaction_no"))).optional();
    }

    private Charge matchingCharge(String paymentNo, BigDecimal amount, String channel, String currency) {
        var charge = find(paymentNo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "支付号不存在"));
        if (charge.amount().compareTo(amount) != 0 || !charge.channel().equals(channel)
                || !charge.currency().equals(currency)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "支付号已绑定其他金额、币种或渠道");
        }
        return charge;
    }

    record Charge(BigDecimal amount, String channel, String currency, String transactionNo, String refundTransactionNo) {
    }

    record Refund(BigDecimal amount, String channel, String currency, String transactionNo) {
    }

    record StatementRow(String kind, String referenceNo, String paymentNo, String transactionNo,
                        BigDecimal amount, String currency, Instant occurredAt) {
    }
}
