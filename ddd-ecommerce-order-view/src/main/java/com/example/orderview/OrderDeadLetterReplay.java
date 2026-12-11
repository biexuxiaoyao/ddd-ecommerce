package com.example.orderview;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Profile("replay")
@Component
class OrderDeadLetterReplay implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(OrderDeadLetterReplay.class);

    private final ConsumerFactory<String, String> consumers;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final String topic;
    private final TopicPartition target;
    private final long offset;
    private final UUID expectedEvent;

    OrderDeadLetterReplay(ConsumerFactory<String, String> consumers, KafkaTemplate<String, String> kafka,
                          ObjectMapper json, @Value("${app.events.topic}") String topic,
                          @Value("${app.events.dead-letter-topic}") String deadLetters,
                          @Value("${app.events.replay.partition}") int partition,
                          @Value("${app.events.replay.offset}") long offset,
                          @Value("${app.events.replay.event-id}") UUID expectedEvent) {
        if (partition < 0 || offset < 0 || topic.equals(deadLetters)) {
            throw new IllegalArgumentException("需要独立死信主题及非负的分区和偏移");
        }
        this.consumers = consumers;
        this.kafka = kafka;
        this.json = json;
        this.topic = topic;
        this.target = new TopicPartition(deadLetters, partition);
        this.offset = offset;
        this.expectedEvent = expectedEvent;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var source = readOne();
        var origin = source.headers().lastHeader(KafkaHeaders.DLT_ORIGINAL_TOPIC);
        if (origin == null || !topic.equals(new String(origin.value(), StandardCharsets.UTF_8))) {
            throw new IllegalArgumentException("死信来源与配置的业务主题不一致");
        }
        var event = json.readValue(source.value(), PaidOrderProjection.Event.class);
        if (event == null || !expectedEvent.equals(event.eventId()) || !event.orderId().equals(source.key())) {
            throw new IllegalArgumentException("死信内容与预期事件或订单键不一致");
        }

        var replay = new ProducerRecord<>(topic, source.key(), source.value());
        var trace = source.headers().lastHeader("trace-id");
        if (trace != null) {
            replay.headers().add(trace);
        }
        var published = kafka.send(replay).get(10, TimeUnit.SECONDS).getRecordMetadata();
        log.info("死信已按原事件 ID 重放 eventId={} partition={} offset={}",
                event.eventId(), published.partition(), published.offset());
    }

    private ConsumerRecord<String, String> readOne() {
        try (var consumer = consumers.createConsumer()) {
            var partitions = List.of(target);
            consumer.assign(partitions);
            var boundsTimeout = Duration.ofSeconds(5);
            long start = consumer.beginningOffsets(partitions, boundsTimeout).get(target);
            long end = consumer.endOffsets(partitions, boundsTimeout).get(target);
            if (offset < start || offset >= end) {
                throw new IllegalArgumentException("死信偏移不在当前保留范围");
            }
            consumer.seek(target, offset);
            long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
            while (System.nanoTime() < deadline) {
                for (var record : consumer.poll(Duration.ofMillis(250)).records(target)) {
                    if (record.offset() == offset) {
                        return record;
                    }
                    if (record.offset() > offset) {
                        throw new IllegalArgumentException("指定死信已不可读");
                    }
                }
            }
            throw new IllegalStateException("等待指定死信超时");
        }
    }
}
