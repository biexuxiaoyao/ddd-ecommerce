package com.example.dddecommerce.domain.catalog;

import java.util.List;
import java.util.Optional;

/** 商品仓储接口（实现位于基础设施层）。 */
public interface ProductRepository {

    void insert(Product product);

    void save(Product product);

    Optional<Product> find(ProductId id);

    Optional<Product> findForUpdate(ProductId id);

    Optional<Product> findBySkuId(SkuId id);

    /** 查询在售商品（CQRS 查询侧使用）。 */
    List<Product> findOnSale();
}
