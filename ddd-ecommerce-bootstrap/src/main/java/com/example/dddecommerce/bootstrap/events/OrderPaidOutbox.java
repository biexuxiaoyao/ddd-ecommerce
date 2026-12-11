package com.example.dddecommerce.bootstrap.events;

import com.example.dddecommerce.application.observation.TradeTrace;
import com.example.dddecommerce.domain.order.event.OrderPaidEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Component
@Profile("postgres")
@ConditionalOnProperty(name = "app.events.kafka.enabled", havingValue = "true")
@RequiredArgsConstructor
class OrderPaidOutbox {

    private final JdbcClient jdbc;
    private final ObjectMapper json;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(OrderPaidEvent event) {
        var message = new PaidMessage(event.getEventId(), event.getOrderId(), event.getPaidAt(),
                event.getTotalAmount().amount(), event.getTotalAmount().currencyCode());
        String payload;
        try {
            payload = json.writeValueAsString(message);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("订单支付事件不可序列化", e);
        }
        jdbc.sql("INSERT INTO t_order_paid_outbox (event_id, order_id, payload, trace_id) VALUES (?, ?, ?, ?)")
                .params(message.eventId(), message.orderId(), payload, TradeTrace.current()).update();
    }

    /** 提交租约后才允许投递，发送期间无需持有数据库锁。 */
    @Transactional
    public Optional<Delivery> claim() {
        UUID token = UUID.randomUUID();
        return jdbc.sql("""
                WITH candidate AS (
                    SELECT event_id FROM t_order_paid_outbox
                    WHERE published_at IS NULL AND (claim_until IS NULL OR claim_until <= CURRENT_TIMESTAMP)
                    ORDER BY created_at, event_id
                    LIMIT 1 FOR UPDATE SKIP LOCKED
                )
                UPDATE t_order_paid_outbox AS outbox
                SET claim_token = ?, claim_until = CURRENT_TIMESTAMP + INTERVAL '15 seconds'
                FROM candidate
                WHERE candidate.event_id = outbox.event_id
                RETURNING outbox.event_id, outbox.order_id, outbox.payload, outbox.trace_id
                """).param(token).query((row, i) -> new Delivery(row.getObject("event_id", UUID.class),
                row.getString("order_id"), row.getString("payload"), row.getString("trace_id"), token)).optional();
    }

    @Transactional
    public void acknowledge(Delivery delivery) {
        jdbc.sql("""
                UPDATE t_order_paid_outbox
                SET published_at = CURRENT_TIMESTAMP, claim_token = NULL, claim_until = NULL
                WHERE event_id = ? AND claim_token = ? AND published_at IS NULL
                """).params(delivery.eventId(), delivery.claimToken()).update();
    }

    record Delivery(UUID eventId, String orderId, String payload, String traceId, UUID claimToken) {
    }

    record PaidMessage(UUID eventId, String orderId, Instant paidAt, BigDecimal amount, String currency) {
    }
}
