package com.example.dddecommerce.infrastructure.catalog;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/** 记录近期已回源确认的空结果，作为负缓存的准入条件。 */
final class RedisMissBloomFilter {

    private static final int BITS = 1 << 20;
    private static final int HASH_COUNT = 4;
    private static final DefaultRedisScript<Long> SEEN_BEFORE = new DefaultRedisScript<>("""
            local seen = 1
            for i = 1, #ARGV do
                if redis.call('GETBIT', KEYS[1], ARGV[i]) == 0 then seen = 0 end
            end
            for i = 1, #ARGV do
                redis.call('SETBIT', KEYS[1], ARGV[i], 1)
            end
            redis.call('EXPIRE', KEYS[1], 60, 'NX')
            return seen
            """, Long.class);

    private final StringRedisTemplate redis;
    private final String key;

    RedisMissBloomFilter(StringRedisTemplate redis, String namespace) {
        this.redis = redis;
        this.key = namespace + ":miss-bloom:v1";
    }

    boolean mightHaveSeen(String productId) {
        ByteBuffer hash = ByteBuffer.wrap(digest(productId));
        String[] offsets = new String[HASH_COUNT];
        for (int i = 0; i < HASH_COUNT; i++) {
            offsets[i] = Integer.toString(hash.getInt() & (BITS - 1));
        }
        return Long.valueOf(1).equals(redis.execute(SEEN_BEFORE, List.of(key), (Object[]) offsets));
    }

    private static byte[] digest(String productId) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(productId.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JDK 缺少 SHA-256", e);
        }
    }
}
