package com.example.dddecommerce.application.observation;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TradeMetrics {

    private final MeterRegistry registry;

    public void checkout(String outcome) {
        registry.counter("commerce.checkout", "outcome", outcome).increment();
    }

    public void payment(String outcome) {
        registry.counter("commerce.payment", "outcome", outcome).increment();
    }
}
