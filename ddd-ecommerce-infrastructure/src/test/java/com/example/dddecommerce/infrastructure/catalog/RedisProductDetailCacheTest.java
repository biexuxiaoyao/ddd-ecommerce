package com.example.dddecommerce.infrastructure.catalog;

import com.example.dddecommerce.application.catalog.ProductDetailChanged;
import com.example.dddecommerce.application.catalog.dto.ProductDTO;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfSystemProperty(named = "ddd.test.redis.port", matches = "[0-9]+")
class RedisProductDetailCacheTest {

    @Test
    void 旧读取无法在失效后覆盖新值_空结果有短期缓存() throws Exception {
        var connections = new LettuceConnectionFactory("127.0.0.1", Integer.getInteger("ddd.test.redis.port"));
        connections.afterPropertiesSet();
        var redis = new StringRedisTemplate(connections);
        String namespace = "ddd-ecommerce:test:catalog:" + UUID.randomUUID();
        var cache = new RedisProductDetailCache(redis, new ObjectMapper(), namespace, false);
        var beganReading = new CountDownLatch(1);
        var releaseOldRead = new CountDownLatch(1);
        var worker = Executors.newSingleThreadExecutor();
        try {
            var pending = worker.submit(() -> cache.read("P1", () -> {
                beganReading.countDown();
                try {
                    assertThat(releaseOldRead.await(5, SECONDS)).isTrue();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
                return Optional.of(product("旧价格快照"));
            }));
            assertThat(beganReading.await(5, SECONDS)).isTrue();

            cache.invalidate(new ProductDetailChanged("P1"));
            assertThat(cache.read("P1", () -> Optional.of(product("新价格快照"))))
                    .contains(product("新价格快照"));
            releaseOldRead.countDown();
            assertThat(pending.get(5, SECONDS)).contains(product("旧价格快照"));
            assertThat(cache.read("P1", () -> { throw new AssertionError("应命中新值"); }))
                    .contains(product("新价格快照"));

            var negativeReads = new AtomicInteger();
            for (int i = 0; i < 2; i++) {
                assertThat(cache.read("missing", () -> {
                    negativeReads.incrementAndGet();
                    return Optional.empty();
                })).isEmpty();
            }
            assertThat(negativeReads.get()).isEqualTo(1);
        } finally {
            releaseOldRead.countDown();
            worker.shutdownNow();
            redis.delete(List.of(namespace + ":{UDE}:detail", namespace + ":{UDE}:generation",
                    namespace + ":{bWlzc2luZw}:detail"));
            connections.destroy();
        }
    }

    @Test
    void 布隆位图让一次性空结果不占负缓存_重复空结果可命中() {
        var connections = new LettuceConnectionFactory("127.0.0.1", Integer.getInteger("ddd.test.redis.port"));
        connections.afterPropertiesSet();
        var redis = new StringRedisTemplate(connections);
        String namespace = "ddd-ecommerce:test:catalog:" + UUID.randomUUID();
        String detail = namespace + ":{bWlzc2luZw}:detail";
        String bloom = namespace + ":miss-bloom:v1";
        var cache = new RedisProductDetailCache(redis, new ObjectMapper(), namespace, true);
        var reads = new AtomicInteger();
        try {
            assertThat(cache.read("missing", () -> { reads.incrementAndGet(); return Optional.empty(); })).isEmpty();
            assertThat(redis.hasKey(detail)).isFalse();
            assertThat(redis.getExpire(bloom)).isBetween(1L, 60L);
            assertThat(cache.read("missing", () -> { reads.incrementAndGet(); return Optional.empty(); })).isEmpty();
            assertThat(cache.read("missing", () -> { throw new AssertionError("应命中负缓存"); })).isEmpty();
            assertThat(reads.get()).isEqualTo(2);

            cache.invalidate(new ProductDetailChanged("missing"));
            assertThat(cache.read("missing", () -> Optional.of(product("新商品")))).contains(product("新商品"));
        } finally {
            redis.delete(List.of(detail, bloom, namespace + ":{bWlzc2luZw}:generation"));
            connections.destroy();
        }
    }

    private ProductDTO product(String name) {
        return new ProductDTO("P1", name, null, "ON_SALE", "在售", List.of());
    }
}
