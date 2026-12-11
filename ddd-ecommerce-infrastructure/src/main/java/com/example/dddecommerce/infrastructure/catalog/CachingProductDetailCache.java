package com.example.dddecommerce.infrastructure.catalog;

import com.example.dddecommerce.application.catalog.ProductDetailCache;
import com.example.dddecommerce.application.catalog.ProductDetailChanged;
import com.example.dddecommerce.application.catalog.dto.ProductDTO;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * 两级商品详情缓存：Caffeine（L1，进程内） + Redis（L2，跨进程）。
 *
 * 为什么要 L1：商品详情是典型「读极多、写极少」，Redis 往返在热点 key 上也要
 * 0.5–2 ms；放到堆内就是纳秒级。它同时天然合并并发回源（Caffeine 的
 * {@code get(key, fn)} 对同一个 key 只允许一个线程去算），等于又多了一层单飞。
 *
 * 代价是**多实例之间不再一致**：本实例改了价，别的实例的 L1 还留着旧值。
 * 三种处理方式，这里选了最保守的第三种：
 *   1. Redis Pub/Sub 广播失效 —— 准实时，但要多维护一条订阅链路；
 *   2. 版本号写进 key —— 一致，但每次读仍要访问 Redis（L1 就没意义了）；
 *   3. **把 L1 的 TTL 压到很短（默认 5 秒）** —— 不一致窗口有界、实现最简单。
 *
 * 因此 L1 的 TTL 是「一致性窗口」而不是「性能参数」：
 * 调大它等于调大最长脏读时间。默认值刻意取得很小，够挡住热点即可。
 *
 * 失效路径：
 *   - 本进程内：监听 {@code ProductDetailChanged} 清掉自己的 L1；
 *   - 跨进程：Redis 层用「代次 + Lua」处理（见 {@code RedisProductDetailCache}），
 *     其它实例的 L1 由各自的 TTL 收敛。
 */
@Component
@Primary
@ConditionalOnProperty(name = "app.catalog.cache.enabled", havingValue = "true")
@Slf4j
class CachingProductDetailCache implements ProductDetailCache {

    private final ProductDetailCache delegate;
    private final Cache<String, Optional<ProductDTO>> local;

    CachingProductDetailCache(
            @Qualifier("redisProductDetailCache") ProductDetailCache delegate,
            @Value("${app.catalog.cache.local.ttl-seconds:5}") long ttlSeconds,
            @Value("${app.catalog.cache.local.max-size:1000}") long maxSize) {
        if (ttlSeconds < 1 || maxSize < 1) {
            throw new IllegalArgumentException("L1 缓存的 TTL 与容量必须为正数");
        }
        this.delegate = delegate;
        this.local = Caffeine.newBuilder()
                .maximumSize(maxSize)
                .expireAfterWrite(Duration.ofSeconds(ttlSeconds))
                .recordStats()
                .build();
    }

    @Override
    public Optional<ProductDTO> read(String productId, Supplier<Optional<ProductDTO>> loadFromDatabase) {
        // Caffeine 保证同一 key 在同一时刻只有一个线程执行 mappingFunction，
        // 所以这里顺带完成了「L1 层的请求合并」，Redis 层甚至不会被并发打到。
        return local.get(productId, id -> delegate.read(id, loadFromDatabase));
    }

    /** 事务提交后清本进程的 L1；Redis 那一级由 delegate 自己监听同一事件处理。 */
    @TransactionalEventListener
    public void invalidate(ProductDetailChanged event) {
        local.invalidate(event.productId());
        log.debug("商品详情 L1 缓存已失效 productId={}", event.productId());
    }

    /** 供指标观测与测试使用：返回不可变的统计快照，不暴露内部 Cache 对象。 */
    com.github.benmanes.caffeine.cache.stats.CacheStats stats() {
        return local.stats();
    }
}
