package com.example.dddecommerce.infrastructure.persistence.jpa;

import com.example.dddecommerce.domain.catalog.ProductStatus;
import com.example.dddecommerce.infrastructure.persistence.po.ProductPO;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/** 商品 JPA 仓储。 */
public interface ProductJpaRepository extends JpaRepository<ProductPO, String> {

    @Query(value = "SELECT * FROM t_product WHERE product_id = :productId FOR UPDATE", nativeQuery = true)
    Optional<ProductPO> findForUpdate(String productId);

    List<ProductPO> findByStatus(ProductStatus status);
}
