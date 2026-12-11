package com.example.dddecommerce.infrastructure.redis;

import com.example.dddecommerce.application.protection.TradeAdmission;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

@Profile("trade-protection")
@Component
class RedisTradeAdmission implements TradeAdmission {

    private static final DefaultRedisScript<Long> ADMIT = new DefaultRedisScript<>("""
            local count = tonumber(redis.call('GET', KEYS[1]) or '0')
            if count >= tonumber(ARGV[1]) then
                local ttl = redis.call('PTTL', KEYS[1])
                if ttl >= 0 then
                    return math.max(1, math.ceil(ttl / 1000))
                end
                redis.call('SET', KEYS[1], 1, 'EX', ARGV[2])
                return 0
            end
            if redis.call('INCR', KEYS[1]) == 1 then
                redis.call('EXPIRE', KEYS[1], ARGV[2])
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final MeterRegistry metrics;
    private final String namespace;
    private final int checkoutLimit;
    private final int paymentLimit;
    private final int windowSeconds;

    RedisTradeAdmission(StringRedisTemplate redis, MeterRegistry metrics,
                        @Value("${app.trade.admission.namespace:ddd-ecommerce:dev:trade-admission}") String namespace,
                        @Value("${app.trade.admission.checkout-limit:100}") int checkoutLimit,
                        @Value("${app.trade.admission.payment-limit:100}") int paymentLimit,
                        @Value("${app.trade.admission.window-seconds:1}") int windowSeconds) {
        if (namespace.isBlank() || checkoutLimit < 1 || paymentLimit < 1 || windowSeconds < 1) {
            throw new IllegalArgumentException("限流命名空间、窗口和请求上限必须有效");
        }
        this.redis = redis;
        this.metrics = metrics;
        this.namespace = namespace;
        this.checkoutLimit = checkoutLimit;
        this.paymentLimit = paymentLimit;
        this.windowSeconds = windowSeconds;
    }

    @Override
    public Decision tryAdmit(Route route) {
        String name = route.name().toLowerCase(Locale.ROOT);
        Decision decision;
        try {
            int limit = route == Route.CHECKOUT ? checkoutLimit : paymentLimit;
            Long retry = redis.execute(ADMIT, List.of(namespace + ":" + name),
                    Integer.toString(limit), Integer.toString(windowSeconds));
            decision = retry == null ? new Decision(Result.UNAVAILABLE, 1)
                    : new Decision(retry == 0 ? Result.ALLOWED : Result.LIMITED, retry);
        } catch (DataAccessException e) {
            decision = new Decision(Result.UNAVAILABLE, 1);
        }
        metrics.counter("commerce.trade.admission", "route", name,
                "outcome", decision.result().name().toLowerCase(Locale.ROOT)).increment();
        return decision;
    }
}
