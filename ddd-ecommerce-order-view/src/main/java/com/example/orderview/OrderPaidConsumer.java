package com.example.orderview;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Component
@Profile("!replay")
class OrderPaidConsumer {

    private static final Logger log = LoggerFactory.getLogger(OrderPaidConsumer.class);

    private final ObjectMapper json;
    private final PaidOrderProjection projection;
    private final MeterRegistry metrics;

    OrderPaidConsumer(ObjectMapper json, PaidOrderProjection projection, MeterRegistry metrics) {
        this.json = json;
        this.projection = projection;
        this.metrics = metrics;
    }

    @KafkaListener(topics = "${app.events.topic}")
    public void receive(ConsumerRecord<String, String> message) throws JsonProcessingException {
        try (var ignored = MDC.putCloseable("traceId", traceId(message))) {
            var event = json.readValue(message.value(), PaidOrderProjection.Event.class);
            boolean applied = projection.apply(event);
            String outcome = applied ? "applied" : "duplicate";
            metrics.counter("commerce.order.view.events", "outcome", outcome).increment();
            if (applied) {
                Duration delay = Duration.between(event.paidAt(), Instant.now());
                if (!delay.isNegative()) {
                    metrics.timer("commerce.order.view.delivery.duration").record(delay);
                }
            }
            log.info("订单查询事件已处理 eventId={} orderId={} outcome={}", event.eventId(), event.orderId(), outcome);
        }
    }

    private String traceId(ConsumerRecord<String, String> message) {
        var header = message.headers().lastHeader("trace-id");
        if (header != null && header.value() != null && header.value().length == 32) {
            String traceId = new String(header.value(), StandardCharsets.US_ASCII);
            if (traceId.matches("[0-9a-f]{32}") && !traceId.equals("0".repeat(32))) {
                return traceId;
            }
        }
        return UUID.randomUUID().toString().replace("-", "");
    }
}
