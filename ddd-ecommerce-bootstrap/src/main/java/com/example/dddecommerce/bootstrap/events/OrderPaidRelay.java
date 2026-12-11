package com.example.dddecommerce.bootstrap.events;

import com.example.dddecommerce.application.observation.TradeTrace;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
@Profile("postgres")
@ConditionalOnProperty(name = "app.events.kafka.enabled", havingValue = "true")
@EnableScheduling
@Slf4j
class OrderPaidRelay {

    private static final int MAX_PER_TICK = 20;

    private final OrderPaidOutbox outbox;
    private final KafkaTemplate<String, String> kafka;
    private final String topic;

    OrderPaidRelay(OrderPaidOutbox outbox, KafkaTemplate<String, String> kafka,
                   @Value("${app.events.kafka.topic}") String topic) {
        this.outbox = outbox;
        this.kafka = kafka;
        this.topic = topic;
    }

    @Bean
    NewTopic orderPaidTopic() {
        return TopicBuilder.name(topic).partitions(3).replicas(1).build();
    }

    @Scheduled(fixedDelayString = "${app.events.kafka.relay-delay-ms:1000}")
    public void sendBatch() {
        for (int index = 0; index < MAX_PER_TICK; index++) {
            var delivery = outbox.claim();
            if (delivery.isEmpty() || !publish(delivery.orElseThrow())) {
                return;
            }
        }
    }

    private boolean publish(OrderPaidOutbox.Delivery event) {
        try (var ignored = TradeTrace.open(event.traceId())) {
            try {
                var message = new ProducerRecord<>(topic, event.orderId(), event.payload());
                message.headers().add(TradeTrace.KAFKA_HEADER, TradeTrace.current().getBytes(StandardCharsets.US_ASCII));
                kafka.send(message).get(9, TimeUnit.SECONDS);
                outbox.acknowledge(event);
                log.info("订单事件已投递 eventId={} orderId={}", event.eventId(), event.orderId());
                return true;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException | TimeoutException | RuntimeException e) {
                log.warn("订单事件待重新投递 eventId={} orderId={}", event.eventId(), event.orderId(), e);
            }
        }
        return false;
    }
}
