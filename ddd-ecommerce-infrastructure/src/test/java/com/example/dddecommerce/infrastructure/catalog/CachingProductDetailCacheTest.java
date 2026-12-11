package com.example.dddecommerce.infrastructure.catalog;

import com.example.dddecommerce.application.catalog.ProductDetailCache;
import com.example.dddecommerce.application.catalog.ProductDetailChanged;
import com.example.dddecommerce.application.catalog.dto.ProductDTO;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 两级缓存的 L1 行为测试（不依赖真实 Redis）。
 *
 * 验证三件事：
 *   1. L1 命中时不会打到 L2；
 *   2. 收到失效事件后，下一次读会重新回源；
 *   3. 并发读同一个 key 时，只有一次真正回源（Caffeine 的 per-key 计算锁）。
 *
 * 第 3 点是很多人对多级缓存的误解：以为 L1 只是"读得快"，
 * 其实它顺带做掉了一层请求合并 —— 单飞不必自己实现。
 */
class CachingProductDetailCacheTest {

    private static final ProductDTO PRODUCT =
            new ProductDTO("P1", "iPhone 15", null, "ON_SALE", "在售", List.of());

    @Test
    void L1命中时不访问L2() {
        var delegate = new CountingCache(PRODUCT);
        var cache = new CachingProductDetailCache(delegate, 60, 100);

        assertThat(cache.read("P1", delegate.database())).isPresent();
        assertThat(delegate.calls()).as("第一次未命中，应回源").isEqualTo(1);

        assertThat(cache.read("P1", delegate.database())).isPresent();
        assertThat(delegate.calls()).as("第二次命中 L1，不应再碰 L2").isEqualTo(1);
    }

    @Test
    void 收到失效事件后重新回源() {
        var delegate = new CountingCache(PRODUCT);
        var cache = new CachingProductDetailCache(delegate, 60, 100);

        cache.read("P1", delegate.database());
        cache.invalidate(new ProductDetailChanged("P1"));
        cache.read("P1", delegate.database());

        assertThat(delegate.calls()).as("失效后应重新回源").isEqualTo(2);
    }

    @Test
    void 其它商品不受失效影响() {
        var delegate = new CountingCache(PRODUCT);
        var cache = new CachingProductDetailCache(delegate, 60, 100);

        cache.read("P1", delegate.database());
        cache.read("P2", delegate.database());
        assertThat(delegate.calls()).isEqualTo(2);

        cache.invalidate(new ProductDetailChanged("P1"));

        cache.read("P2", delegate.database());
        assertThat(delegate.calls()).as("P2 的 L1 仍然有效").isEqualTo(2);
    }

    @Test
    void 并发读同一商品只回源一次() throws Exception {
        var delegate = new CountingCache(PRODUCT, 120);   // 回源故意变慢，放大竞争窗口
        var cache = new CachingProductDetailCache(delegate, 60, 100);

        int threads = 16;
        var ready = new CountDownLatch(threads);
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(threads);
        try {
            for (int i = 0; i < threads; i++) {
                pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    cache.read("P1", delegate.database());
                    return null;
                });
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            pool.shutdown();
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        } finally {
            pool.shutdownNow();
        }

        assertThat(delegate.calls())
                .as("Caffeine 对同一 key 只允许一个线程计算，其余等待结果")
                .isEqualTo(1);
        assertThat(cache.stats().hitCount())
                .as("其余线程应命中 L1")
                .isGreaterThanOrEqualTo(threads - 1);
    }

    /** 只统计"真正被调用了多少次"的 L2 替身。 */
    private static final class CountingCache implements ProductDetailCache {

        private final ProductDTO value;
        private final long delayMs;
        private final AtomicInteger calls = new AtomicInteger();

        CountingCache(ProductDTO value) {
            this(value, 0);
        }

        CountingCache(ProductDTO value, long delayMs) {
            this.value = value;
            this.delayMs = delayMs;
        }

        @Override
        public Optional<ProductDTO> read(String productId, Supplier<Optional<ProductDTO>> loadFromDatabase) {
            calls.incrementAndGet();
            if (delayMs > 0) {
                try {
                    Thread.sleep(delayMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            return value.productId().equals(productId) ? Optional.of(value) : Optional.empty();
        }

        int calls() {
            return calls.get();
        }

        Supplier<Optional<ProductDTO>> database() {
            return () -> Optional.of(value);
        }
    }
}
