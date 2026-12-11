package com.example.dddecommerce.infrastructure.redis;

import com.example.dddecommerce.application.protection.TradeAdmission.Decision;
import com.example.dddecommerce.application.protection.TradeAdmission.Result;
import com.example.dddecommerce.application.protection.TradeAdmission.Route;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@EnabledIfSystemProperty(named = "ddd.test.redis.port", matches = "[0-9]+")
class RedisTradeAdmissionTest {

    @Test
    void 两个实例共享原子上限_支付额度独立且窗口到期后恢复() throws Exception {
        var firstConnection = connection();
        var secondConnection = connection();
        var redis = new StringRedisTemplate(firstConnection);
        var metrics = new SimpleMeterRegistry();
        String namespace = "ddd-ecommerce:test:admission:" + UUID.randomUUID();
        var left = new RedisTradeAdmission(redis, metrics, namespace, 3, 1, 5);
        var right = new RedisTradeAdmission(new StringRedisTemplate(secondConnection), metrics, namespace, 3, 1, 5);
        var pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<Decision>> attempts = IntStream.range(0, 8)
                    .mapToObj(index -> pool.submit(() -> (index % 2 == 0 ? left : right).tryAdmit(Route.CHECKOUT)))
                    .toList();
            int allowed = 0;
            for (var attempt : attempts) {
                Decision decision = attempt.get(4, TimeUnit.SECONDS);
                if (decision.result() == Result.ALLOWED) {
                    allowed++;
                } else {
                    assertThat(decision.result()).isEqualTo(Result.LIMITED);
                    assertThat(decision.retryAfterSeconds()).isBetween(1L, 5L);
                }
            }
            assertThat(allowed).isEqualTo(3);
            assertThat(left.tryAdmit(Route.PAYMENT).result()).isEqualTo(Result.ALLOWED);
            assertThat(right.tryAdmit(Route.PAYMENT).result()).isEqualTo(Result.LIMITED);
            redis.expire(namespace + ":checkout", Duration.ofMillis(50));
            await().atMost(Duration.ofSeconds(3)).until(() -> !redis.hasKey(namespace + ":checkout"));
            assertThat(right.tryAdmit(Route.CHECKOUT).result()).isEqualTo(Result.ALLOWED);
        } finally {
            pool.shutdownNow();
            try {
                redis.delete(List.of(namespace + ":checkout", namespace + ":payment"));
            } finally {
                firstConnection.destroy();
                secondConnection.destroy();
                metrics.close();
            }
        }
    }

    private LettuceConnectionFactory connection() {
        var connection = new LettuceConnectionFactory("127.0.0.1", Integer.getInteger("ddd.test.redis.port"));
        connection.afterPropertiesSet();
        return connection;
    }
}
