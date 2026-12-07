package com.example.dddecommerce.bootstrap;

import com.example.dddecommerce.application.observation.TradeMetrics;
import com.example.dddecommerce.application.order.OrderApplicationService;
import com.example.dddecommerce.application.order.OrderPaymentWindow;
import com.example.dddecommerce.infrastructure.redis.RedisLease;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "app.orders.expiry.enabled", havingValue = "true")
@Slf4j
class OrderExpiryJob {

    private static final int BATCH_SIZE = 50;
    private static final Duration LEASE_TTL = Duration.ofSeconds(20);

    private final OrderApplicationService orders;
    private final OrderPaymentWindow paymentWindow;
    private final RedisLease leases;
    private final TradeMetrics metrics;
    private final String key;

    OrderExpiryJob(OrderApplicationService orders, OrderPaymentWindow paymentWindow,
                   RedisLease leases, TradeMetrics metrics,
                   @Value("${app.orders.expiry.lock-key:ddd-ecommerce:dev:order-expiry}") String key) {
        this.orders = orders;
        this.paymentWindow = paymentWindow;
        this.leases = leases;
        this.metrics = metrics;
        this.key = key;
    }

    @Scheduled(fixedDelayString = "${app.orders.expiry.scan-delay-ms:5000}")
    public void closeExpiredOrders() {
        var acquired = leases.tryAcquire(key, LEASE_TTL);
        if (acquired.isEmpty()) {
            return;
        }
        try (var lease = acquired.orElseThrow()) {
            var cutoff = paymentWindow.cutoff();
            for (var id : orders.findExpiredCandidates(cutoff, BATCH_SIZE)) {
                try {
                    if (orders.cancelIfExpired(id, cutoff)) {
                        metrics.orderExpired();
                        log.info("超时订单已关闭 orderId={}", id.value());
                    }
                } catch (RuntimeException exception) {
                    log.error("超时关单失败 orderId={}", id.value(), exception);
                }
            }
        }
    }
}
