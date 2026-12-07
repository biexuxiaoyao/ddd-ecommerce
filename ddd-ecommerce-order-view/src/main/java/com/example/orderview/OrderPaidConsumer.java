package com.example.orderview;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class OrderPaidConsumer {

    private final ObjectMapper json;
    private final PaidOrderProjection projection;

    OrderPaidConsumer(ObjectMapper json, PaidOrderProjection projection) {
        this.json = json;
        this.projection = projection;
    }

    @KafkaListener(topics = "${app.events.topic}")
    public void receive(String value) throws JsonProcessingException {
        projection.apply(json.readValue(value, PaidOrderProjection.Event.class));
    }
}
