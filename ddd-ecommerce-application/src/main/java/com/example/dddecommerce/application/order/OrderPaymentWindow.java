package com.example.dddecommerce.application.order;

import com.example.dddecommerce.domain.order.Order;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Component
public class OrderPaymentWindow {

    private final Clock clock;
    private final boolean enabled;
    private final Duration timeout;

    public OrderPaymentWindow(Clock clock,
                              @Value("${app.orders.expiry.enabled:false}") boolean enabled,
                              @Value("${app.orders.expiry.timeout:PT30M}") Duration timeout) {
        if (timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("订单支付窗口必须为正数");
        }
        this.clock = clock;
        this.enabled = enabled;
        this.timeout = timeout;
    }

    public Instant cutoff() {
        return clock.instant().minus(timeout);
    }

    public boolean isExpired(Order order) {
        return enabled && !order.getCreatedAt().isAfter(cutoff());
    }
}
