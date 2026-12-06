package com.example.dddecommerce.infrastructure.repository;

import com.example.dddecommerce.domain.cart.Cart;
import com.example.dddecommerce.domain.cart.CartRepository;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 购物车仓储的【内存实现】（演示用）。
 *
 * DDD 要点：仓储接口不变时实现可替换——
 * 生产环境换成 RedisRepositoryImpl / CartRedisRepositoryImpl，
 * 领域层与应用层一行代码都不用改。这就是依赖倒置带来的架构弹性。
 */
@Repository
public class InMemoryCartRepository implements CartRepository {

    private final Map<String, Cart> store = new ConcurrentHashMap<>();

    @Override
    public void save(Cart cart) {
        store.put(cart.getId(), cart);
    }

    @Override
    public Optional<Cart> findByCustomerId(String customerId) {
        return Optional.ofNullable(store.get(customerId));
    }
}
