package com.example.dddecommerce.infrastructure.persistence.jpa;

import com.example.dddecommerce.domain.catalog.ProductStatus;
import com.example.dddecommerce.infrastructure.persistence.po.ProductPO;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/** 商品 JPA 仓储。 */
public interface ProductJpaRepository extends JpaRepository<ProductPO, String> {

    @Query(value = "SELECT * FROM t_product WHERE product_id = :productId FOR UPDATE", nativeQuery = true)
    Optional<ProductPO> findForUpdate(String productId);

    @Query("select p from ProductPO p join p.skus sku where sku.skuId = :skuId")
    Optional<ProductPO> findBySkuId(String skuId);

    /**
     * 在售商品列表。
     *
     * {@code @EntityGraph} 把「1 条查商品 + 每个商品一条查 SKU」的 N+1
     * 压成单条 left join。不加时 3 个商品会产生 4 条 SQL。
     *
     * 回归由 {@code QueryStatementCountTest} 守着。
     */
    @EntityGraph(attributePaths = "skus")
    List<ProductPO> findByStatus(ProductStatus status);
}
