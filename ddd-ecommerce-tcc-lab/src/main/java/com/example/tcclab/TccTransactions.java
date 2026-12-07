package com.example.tcclab;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Repository
@Profile("coordinator & !inventory & !wallet")
class TccTransactions {

    private final JdbcClient jdbc;
    private final Duration tryWindow;

    TccTransactions(JdbcClient jdbc, @Value("${app.tcc.try-window:PT15S}") Duration tryWindow) {
        if (tryWindow.isZero() || tryWindow.isNegative()) {
            throw new IllegalArgumentException("TCC Try 窗口必须为正数");
        }
        this.jdbc = jdbc;
        this.tryWindow = tryWindow;
    }

    @Transactional
    public Transaction create(UUID id, long stock, long walletCents) {
        if (stock <= 0 || walletCents <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "数量和金额必须大于零");
        }
        var now = OffsetDateTime.now(ZoneOffset.UTC);
        jdbc.sql("""
                INSERT INTO tcc_transaction (id, stock, wallet_cents, status, try_until, next_attempt_at)
                VALUES (?, ?, ?, 'TRYING', ?, ?) ON CONFLICT DO NOTHING
                """).params(id, stock, walletCents, now.plus(tryWindow), now).update();
        var transaction = get(id);
        if (transaction.stock() != stock || transaction.walletCents() != walletCents) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "同一事务号须复用原始参数");
        }
        return transaction;
    }

    Transaction get(UUID id) {
        return jdbc.sql("SELECT * FROM tcc_transaction WHERE id = ?").param(id)
                .query(this::map).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "事务不存在"));
    }

    List<Transaction> dueTransactions() {
        return jdbc.sql("""
                SELECT * FROM tcc_transaction
                WHERE status IN ('TRYING', 'CONFIRMING', 'CANCELLING') AND next_attempt_at <= CURRENT_TIMESTAMP
                ORDER BY next_attempt_at, id
                LIMIT 16
                """).query(this::map).list();
    }

    void advance(Transaction transaction, Status next) {
        jdbc.sql("""
                UPDATE tcc_transaction SET status = ?, next_attempt_at = ? WHERE id = ? AND status = ?
                """).params(next.name(), OffsetDateTime.now(ZoneOffset.UTC), transaction.id(),
                transaction.status().name()).update();
    }

    void retryLater(Transaction transaction) {
        jdbc.sql("UPDATE tcc_transaction SET next_attempt_at = ? WHERE id = ? AND status = ?")
                .params(OffsetDateTime.now(ZoneOffset.UTC).plusSeconds(1), transaction.id(),
                        transaction.status().name()).update();
    }

    private Transaction map(ResultSet row, int index) throws SQLException {
        return new Transaction(row.getObject("id", UUID.class), row.getLong("stock"), row.getLong("wallet_cents"),
                Status.valueOf(row.getString("status")), row.getObject("try_until", OffsetDateTime.class));
    }

    enum Status { TRYING, CONFIRMING, CANCELLING, CONFIRMED, CANCELLED }

    record Transaction(UUID id, long stock, long walletCents, Status status, OffsetDateTime tryUntil) {
    }
}
