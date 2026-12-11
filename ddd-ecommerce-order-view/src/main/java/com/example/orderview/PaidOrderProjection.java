package com.example.orderview;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
class PaidOrderProjection {

    private final JdbcClient jdbc;

    PaidOrderProjection(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public boolean apply(Event event) {
        int inserted = jdbc.sql("INSERT INTO processed_order_event (event_id) VALUES (?) ON CONFLICT DO NOTHING")
                .param(event.eventId()).update();
        if (inserted == 1) {
            jdbc.sql("""
                    INSERT INTO paid_order_view (order_id, paid_at, amount, currency) VALUES (?, ?, ?, ?)
                    ON CONFLICT DO NOTHING
                    """).params(event.orderId(), event.paidAt().atOffset(ZoneOffset.UTC),
                    event.amount(), event.currency()).update();
        }
        return inserted == 1;
    }

    public Optional<View> find(String orderId) {
        return jdbc.sql("SELECT paid_at, amount, currency FROM paid_order_view WHERE order_id = ?")
                .param(orderId).query((row, index) -> new View(orderId,
                        row.getObject("paid_at", OffsetDateTime.class).toInstant(),
                        row.getBigDecimal("amount"), row.getString("currency"))).optional();
    }

    record Event(UUID eventId, String orderId, Instant paidAt, BigDecimal amount, String currency) {
        Event {
            Objects.requireNonNull(eventId);
            Objects.requireNonNull(orderId);
            Objects.requireNonNull(paidAt);
            Objects.requireNonNull(amount);
            currency = currency == null ? "CNY" : currency;
        }
    }

    record View(String orderId, Instant paidAt, BigDecimal amount, String currency) {
    }
}
