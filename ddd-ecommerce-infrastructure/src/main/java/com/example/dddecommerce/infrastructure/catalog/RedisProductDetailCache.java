package com.example.dddecommerce.infrastructure.catalog;

import com.example.dddecommerce.application.catalog.ProductDetailCache;
import com.example.dddecommerce.application.catalog.ProductDetailChanged;
import com.example.dddecommerce.application.catalog.dto.ProductDTO;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

@Component
@Slf4j
@ConditionalOnProperty(name = "app.catalog.cache.enabled", havingValue = "true")
class RedisProductDetailCache implements ProductDetailCache {

    private static final DefaultRedisScript<Long> STORE_IF_CURRENT = new DefaultRedisScript<>("""
            local current = redis.call('GET', KEYS[1]) or ''
            if current ~= ARGV[1] then return 0 end
            redis.call('SET', KEYS[2], ARGV[2], 'EX', ARGV[3])
            return 1
            """, Long.class);
    private static final DefaultRedisScript<Long> INVALIDATE = new DefaultRedisScript<>("""
            redis.call('SET', KEYS[1], ARGV[1])
            return redis.call('DEL', KEYS[2])
            """, Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final String namespace;
    private final Optional<RedisMissBloomFilter> missFilter;
    private final ConcurrentHashMap<Miss, CompletableFuture<Optional<ProductDTO>>> inFlight = new ConcurrentHashMap<>();

    RedisProductDetailCache(StringRedisTemplate redis, ObjectMapper json,
                            @Value("${app.catalog.cache.namespace:ddd-ecommerce:dev:catalog}") String namespace,
                            @Value("${app.catalog.cache.miss-bloom-enabled:false}") boolean bloomEnabled) {
        this.redis = redis;
        this.json = json;
        this.namespace = namespace;
        this.missFilter = bloomEnabled ? Optional.of(new RedisMissBloomFilter(redis, namespace)) : Optional.empty();
    }

    @Override
    public Optional<ProductDTO> read(String productId, Supplier<Optional<ProductDTO>> loadFromDatabase) {
        List<String> keys = keys(productId);
        List<String> snapshot;
        try {
            snapshot = redis.opsForValue().multiGet(keys);
            if (snapshot != null && snapshot.get(1) != null) {
                return Optional.ofNullable(json.readValue(snapshot.get(1), ProductDTO.class));
            }
        } catch (DataAccessException | JsonProcessingException e) {
            log.debug("商品缓存读取失败，回源 productId={}", productId, e);
            return loadFromDatabase.get();
        }
        String generation = snapshot == null || snapshot.get(0) == null ? "" : snapshot.get(0);
        var miss = new Miss(productId, generation);
        var result = new CompletableFuture<Optional<ProductDTO>>();
        var running = inFlight.putIfAbsent(miss, result);
        if (running != null) {
            try {
                return running.join();
            } catch (CompletionException e) {
                if (e.getCause() instanceof RuntimeException cause) {
                    throw cause;
                }
                throw e;
            }
        }
        try {
            var value = loadFromDatabase.get();
            store(productId, keys, generation, value);
            result.complete(value);
            return value;
        } catch (RuntimeException | Error e) {
            result.completeExceptionally(e);
            throw e;
        } finally {
            inFlight.remove(miss, result);
        }
    }

    @TransactionalEventListener
    public void invalidate(ProductDetailChanged event) {
        try {
            redis.execute(INVALIDATE, keys(event.productId()), UUID.randomUUID().toString());
        } catch (DataAccessException e) {
            log.warn("商品缓存失效失败，将由 TTL 收敛 productId={}", event.productId(), e);
        }
    }

    private void store(String productId, List<String> keys, String generation, Optional<ProductDTO> value) {
        int ttl = value.isPresent() ? ThreadLocalRandom.current().nextInt(45, 76) : 5;
        try {
            if (value.isEmpty() && missFilter.filter(filter -> !filter.mightHaveSeen(productId)).isPresent()) {
                return;
            }
            redis.execute(STORE_IF_CURRENT, keys, generation, json.writeValueAsString(value.orElse(null)),
                    Integer.toString(ttl));
        } catch (DataAccessException | JsonProcessingException e) {
            log.debug("商品缓存回填失败", e);
        }
    }

    private List<String> keys(String productId) {
        String tag = Base64.getUrlEncoder().withoutPadding().encodeToString(productId.getBytes(StandardCharsets.UTF_8));
        String prefix = namespace + ":{" + tag + "}";
        return List.of(prefix + ":generation", prefix + ":detail");
    }

    private record Miss(String productId, String generation) {
    }
}
