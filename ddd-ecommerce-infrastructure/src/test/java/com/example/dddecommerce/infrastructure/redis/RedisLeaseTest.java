package com.example.dddecommerce.infrastructure.redis;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@EnabledIfSystemProperty(named = "ddd.test.redis.port", matches = "[0-9]+")
class RedisLeaseTest {

    @Test
    void 旧持有者迟到解锁不会删除新租约() {
        var connections = new LettuceConnectionFactory("127.0.0.1", Integer.getInteger("ddd.test.redis.port"));
        connections.afterPropertiesSet();
        var redis = new StringRedisTemplate(connections);
        var firstInstance = new RedisLease(redis);
        var secondInstance = new RedisLease(redis);
        String key = "ddd-ecommerce:test:expiry:" + UUID.randomUUID();
        Duration ttl = Duration.ofSeconds(10);
        try {
            var oldLease = firstInstance.tryAcquire(key, ttl).orElseThrow();
            assertThat(secondInstance.tryAcquire(key, ttl)).isEmpty();
            redis.expire(key, Duration.ofMillis(50));
            await().atMost(Duration.ofSeconds(3)).until(() -> Boolean.FALSE.equals(redis.hasKey(key)));
            try (var newLease = secondInstance.tryAcquire(key, ttl).orElseThrow()) {
                oldLease.close();
                assertThat(firstInstance.tryAcquire(key, ttl)).isEmpty();
            }
            assertThat(redis.hasKey(key)).isFalse();
        } finally {
            redis.delete(key);
            connections.destroy();
        }
    }
}
