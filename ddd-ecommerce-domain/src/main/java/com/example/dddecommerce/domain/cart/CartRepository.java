package com.example.dddecommerce.domain.cart;

import java.util.Optional;

/** 购物车仓储接口。示例中基础设施层提供内存实现，生产环境建议 Redis 实现。 */
public interface CartRepository {

    void save(Cart cart);

    Optional<Cart> findByCustomerId(String customerId);
}
