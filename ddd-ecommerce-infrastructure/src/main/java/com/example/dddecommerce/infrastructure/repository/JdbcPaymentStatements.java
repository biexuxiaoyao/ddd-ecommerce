package com.example.dddecommerce.infrastructure.repository;

import com.example.dddecommerce.application.payment.PaymentStatement;
import com.example.dddecommerce.application.payment.PaymentStatementStore;
import com.example.dddecommerce.domain.shared.model.Money;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static com.example.dddecommerce.application.payment.PaymentStatementReconciliation.MAX_LOCAL_ENTRIES;

@Repository
@RequiredArgsConstructor
class JdbcPaymentStatements implements PaymentStatementStore {

    private final JdbcClient jdbc;
    private final NamedParameterJdbcTemplate batch;

    @Override
    public Optional<Report> find(String id) {
        return jdbc.sql("""
                SELECT batch_id, content_digest, channel_rows, matched, differences
                FROM t_payment_statement WHERE batch_id = :id
                """).param("id", id).query((row, i) -> new Report(row.getString("batch_id"),
                row.getString("content_digest"), row.getInt("channel_rows"), row.getInt("matched"),
                row.getInt("differences"))).optional();
    }

    @Override
    public void insertBatch(String id, PaymentStatement statement, String digest, Instant importedAt) {
        jdbc.sql("""
                INSERT INTO t_payment_statement
                    (batch_id, channel, bill_date, content_digest, imported_at, channel_rows, matched, differences)
                VALUES (:id, :channel, :date, :digest, :imported, :rows, 0, 0)
                """).param("id", id).param("channel", statement.channel().name()).param("date", statement.date())
                .param("digest", digest).param("imported", Timestamp.from(importedAt))
                .param("rows", statement.entries().size()).update();
    }

    @Override
    public List<LocalEntry> confirmed(PaymentStatement statement) {
        var date = statement.date();
        var references = statement.entries().stream().map(PaymentStatement.Row::referenceNo).distinct().toList();
        return jdbc.sql("""
                SELECT kind, reference_no, payment_no, txn_no, amount, currency, confirmed_at, amount_minor
                FROM (
                    SELECT 'CAPTURE' AS kind, payment_no AS reference_no, payment_no, channel, amount, currency,
                        third_party_txn_no AS txn_no, paid_at AS confirmed_at, CAST(NULL AS bigint) AS amount_minor
                    FROM t_payment
                    UNION ALL
                    SELECT 'REFUND', payment_no, payment_no, channel, amount, currency, refund_txn_no, refunded_at, NULL
                    FROM t_payment
                    UNION ALL
                    SELECT 'PARTIAL_REFUND', r.refund_no, r.payment_no, p.channel, NULL, r.currency,
                        r.channel_txn_no, r.confirmed_at, r.amount_minor
                    FROM t_partial_refund r JOIN t_payment p ON p.payment_no = r.payment_no
                    WHERE r.status = 'SUCCEEDED'
                ) AS confirmed
                WHERE channel = :channel AND confirmed_at IS NOT NULL AND txn_no IS NOT NULL
                    AND ((confirmed_at >= :startAt AND confirmed_at < :endAt) OR reference_no IN (:refs))
                LIMIT :rowLimit
                """).param("channel", statement.channel().name())
                .param("startAt", Timestamp.from(date.atStartOfDay(ZoneOffset.UTC).toInstant()))
                .param("endAt", Timestamp.from(date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()))
                .param("refs", references.isEmpty() ? List.of("") : references)
                .param("rowLimit", MAX_LOCAL_ENTRIES + 1)
                .query((row, i) -> {
                    var kind = PaymentStatement.Kind.valueOf(row.getString("kind"));
                    String currency = row.getString("currency");
                    var amount = kind == PaymentStatement.Kind.PARTIAL_REFUND
                            ? Money.fromMinorUnits(row.getLong("amount_minor"), currency)
                            : Money.of(row.getBigDecimal("amount"), currency);
                    return new LocalEntry(new PaymentStatement.Key(kind, row.getString("reference_no")),
                            new Evidence(row.getString("payment_no"), row.getString("txn_no"), amount,
                                    row.getTimestamp("confirmed_at").toInstant()));
                }).list();
    }

    @Override
    public void saveDifferences(String id, List<Difference> differences) {
        var parameters = differences.stream().map(difference -> {
            var row = new MapSqlParameterSource().addValue("id", id)
                    .addValue("kind", difference.key().kind().name())
                    .addValue("reference", difference.key().referenceNo())
                    .addValue("issue", difference.issue().name());
            fields(row, "local", difference.local());
            fields(row, "channel", difference.channel());
            return row;
        }).toArray(SqlParameterSource[]::new);
        batch.batchUpdate("""
                INSERT INTO t_payment_statement_difference
                    (batch_id, kind, reference_no, issue, local_payment_no, local_txn_no, local_amount_minor,
                     local_currency, local_confirmed_at, channel_payment_no, channel_txn_no, channel_amount_minor,
                     channel_currency, channel_occurred_at)
                VALUES (:id, :kind, :reference, :issue, :localPayment, :localTxn, :localMinor, :localCurrency,
                        :localAt, :channelPayment, :channelTxn, :channelMinor, :channelCurrency, :channelAt)
                """, parameters);
    }

    private void fields(MapSqlParameterSource out, String side, Evidence evidence) {
        out.addValue(side + "Payment", evidence == null ? null : evidence.paymentNo())
                .addValue(side + "Txn", evidence == null ? null : evidence.transactionNo())
                .addValue(side + "Minor", evidence == null ? null : evidence.amount().minorUnits())
                .addValue(side + "Currency", evidence == null ? null : evidence.amount().currencyCode())
                .addValue(side + "At", evidence == null ? null : Timestamp.from(evidence.occurredAt()));
    }

    @Override
    public void finish(String id, int matched, int differences) {
        jdbc.sql("""
                UPDATE t_payment_statement SET matched = :matched, differences = :differences WHERE batch_id = :id
                """).param("id", id).param("matched", matched).param("differences", differences).update();
    }
}
