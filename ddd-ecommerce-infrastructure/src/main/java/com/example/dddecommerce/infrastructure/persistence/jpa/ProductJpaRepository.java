package com.example.dddecommerce.infrastructure.persistence.jpa;

import com.example.dddecommerce.domain.catalog.ProductStatus;
import com.example.dddecommerce.infrastructure.persistence.po.ProductPO;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 商品 JPA 仓储。 */
public interface ProductJpaRepository extends JpaRepository<ProductPO, String> {

    List<ProductPO> findByStatus(ProductStatus status);
}
