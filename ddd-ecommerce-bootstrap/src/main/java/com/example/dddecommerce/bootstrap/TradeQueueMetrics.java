package com.example.dddecommerce.bootstrap;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;

@Component
@Profile("postgres")
@EnableScheduling
class TradeQueueMetrics {

    private final JdbcClient jdbc;
    private final QueueSnapshot refunds;
    private final Optional<QueueSnapshot> outbox;

    TradeQueueMetrics(JdbcClient jdbc, MeterRegistry registry, Clock clock,
                      @Value("${app.events.kafka.enabled:false}") boolean measureOutbox) {
        this.jdbc = jdbc;
        refunds = new QueueSnapshot(registry, clock, "commerce.refund");
        outbox = measureOutbox
                ? Optional.of(new QueueSnapshot(registry, clock, "commerce.outbox")) : Optional.empty();
    }

    @Scheduled(fixedDelayString = "${app.observation.queue-metrics-delay-ms:5000}")
    void refresh() {
        refunds.update(read("""
                SELECT count(*) AS pending_count, min(refund_requested_at) AS oldest
                FROM t_payment WHERE status = 'REFUND_PENDING'
                """));
        outbox.ifPresent(snapshot -> snapshot.update(read("""
                SELECT count(*) AS pending_count, min(created_at) AS oldest
                FROM t_order_paid_outbox WHERE published_at IS NULL
                """)));
    }

    private Pending read(String sql) {
        return jdbc.sql(sql).query((row, index) -> {
            OffsetDateTime oldest = row.getObject("oldest", OffsetDateTime.class);
            return new Pending(row.getLong("pending_count"), oldest == null ? null : oldest.toInstant());
        }).single();
    }

    private record Pending(long count, Instant oldest) {
    }

    private static final class QueueSnapshot {

        private final Clock clock;
        private volatile Pending pending = new Pending(0, null);

        QueueSnapshot(MeterRegistry registry, Clock clock, String prefix) {
            this.clock = clock;
            Gauge.builder(prefix + ".pending", this, snapshot -> snapshot.pending.count()).register(registry);
            Gauge.builder(prefix + ".oldest.seconds", this, QueueSnapshot::oldestSeconds)
                    .baseUnit("seconds").register(registry);
        }

        void update(Pending value) {
            pending = value;
        }

        private double oldestSeconds() {
            Instant oldest = pending.oldest();
            return oldest == null ? 0 : Math.max(0, Duration.between(oldest, clock.instant()).toMillis() / 1000.0);
        }
    }
}
