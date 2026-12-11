package com.example.dddecommerce.infrastructure.acl;

import com.example.dddecommerce.domain.payment.gateway.PaymentResultUnknownException;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadConfig;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;

import java.time.Duration;
import java.util.function.Supplier;

@Profile("trade-protection")
@Component
@ConditionalOnProperty(name = "app.payment.gateway", havingValue = "http")
class HttpPaymentProtection {

    private final CircuitBreaker breaker;
    private final Bulkhead bulkhead;
    private final MeterRegistry metrics;

    HttpPaymentProtection(MeterRegistry metrics,
                          @Value("${app.payment.protection.max-concurrent:8}") int concurrency,
                          @Value("${app.payment.protection.window-size:10}") int window,
                          @Value("${app.payment.protection.minimum-calls:5}") int minimumCalls,
                          @Value("${app.payment.protection.open-millis:5000}") long openMillis) {
        this.metrics = metrics;
        breaker = CircuitBreaker.of("payment-http", CircuitBreakerConfig.custom()
                .slidingWindowSize(window).minimumNumberOfCalls(minimumCalls)
                .failureRateThreshold(50).permittedNumberOfCallsInHalfOpenState(1)
                .waitDurationInOpenState(Duration.ofMillis(openMillis))
                .ignoreException(error -> error.getCause() instanceof HttpClientErrorException clientError
                        && clientError.getStatusCode().value() != 429)
                .build());
        bulkhead = Bulkhead.of("payment-http", BulkheadConfig.custom()
                .maxConcurrentCalls(concurrency).maxWaitDuration(Duration.ZERO).build());
        breaker.getEventPublisher().onStateTransition(event -> metrics.counter("commerce.payment.channel.transitions",
                "state", event.getStateTransition().getToState().name()).increment());
    }

    <T> T call(Supplier<T> request) {
        try {
            return bulkhead.executeSupplier(() -> breaker.executeSupplier(request));
        } catch (BulkheadFullException busy) {
            throw unavailable("busy", busy);
        } catch (CallNotPermittedException open) {
            throw unavailable("open", open);
        }
    }

    private PaymentResultUnknownException unavailable(String reason, RuntimeException cause) {
        metrics.counter("commerce.payment.channel.rejected", "reason", reason).increment();
        return new PaymentResultUnknownException("支付渠道暂不可用，等待恢复确认", cause);
    }
}
