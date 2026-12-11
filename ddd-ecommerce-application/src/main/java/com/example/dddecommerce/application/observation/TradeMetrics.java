package com.example.dddecommerce.application.observation;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
public class TradeMetrics {

    private final MeterRegistry registry;

    public void checkout(String outcome, long started) {
        registry.counter("commerce.checkout", "outcome", outcome).increment();
        registry.timer("commerce.checkout.duration", "outcome", outcome)
                .record(System.nanoTime() - started, TimeUnit.NANOSECONDS);
    }

    public void paymentRequest(String outcome, long started) {
        registry.counter("commerce.payment.requests", "outcome", outcome).increment();
        registry.timer("commerce.payment.request.duration", "outcome", outcome)
                .record(System.nanoTime() - started, TimeUnit.NANOSECONDS);
    }

    public void refundSucceeded(Instant requestedAt, Instant confirmedAt) {
        registry.counter("commerce.refund", "outcome", "succeeded").increment();
        if (requestedAt != null && !confirmedAt.isBefore(requestedAt)) {
            registry.timer("commerce.refund.confirmation.duration")
                    .record(Duration.between(requestedAt, confirmedAt));
        }
    }

    public void orderExpired() {
        registry.counter("commerce.order.expired").increment();
    }

    public void payment(String outcome) {
        registry.counter("commerce.payment", "outcome", outcome).increment();
    }
}
