package com.example.orderview;

import com.fasterxml.jackson.core.JsonProcessingException;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@SpringBootApplication
public class OrderViewApplication {

    public static void main(String[] args) {
        var context = SpringApplication.run(OrderViewApplication.class, args);
        if (context.getEnvironment().matchesProfiles("replay")) {
            context.close();
        }
    }

    @Bean
    NewTopic orderViewDeadLetterTopic(@Value("${app.events.dead-letter-topic}") String topic) {
        return TopicBuilder.name(topic).partitions(3).replicas(1).build();
    }

    @Bean
    DefaultErrorHandler orderViewRetry(KafkaTemplate<String, String> kafka, MeterRegistry metrics,
                                       @Value("${app.events.topic}") String sourceTopic,
                                       @Value("${app.events.dead-letter-topic}") String deadLetterTopic) {
        if (sourceTopic.equals(deadLetterTopic)) {
            throw new IllegalArgumentException("订单事件和死信必须使用独立主题");
        }
        var log = LoggerFactory.getLogger(OrderViewApplication.class);
        var recoverer = new DeadLetterPublishingRecoverer(kafka,
                (record, failure) -> new TopicPartition(deadLetterTopic, -1));
        recoverer.setFailIfSendResultIsError(true);
        var handler = new DefaultErrorHandler((record, failure) -> {
            try {
                recoverer.accept(record, failure);
            } catch (RuntimeException exception) {
                metrics.counter("commerce.order.view.dead.letter", "outcome", "publish_failed").increment();
                throw exception;
            }
            metrics.counter("commerce.order.view.dead.letter", "outcome", "quarantined").increment();
            log.warn("已隔离订单事件 topic={} partition={} offset={}", record.topic(), record.partition(), record.offset());
        }, new FixedBackOff(500L, 2L));
        handler.addNotRetryableExceptions(JsonProcessingException.class);
        return handler;
    }
}
