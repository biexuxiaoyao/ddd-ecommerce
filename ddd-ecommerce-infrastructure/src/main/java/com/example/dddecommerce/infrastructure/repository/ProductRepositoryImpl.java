package com.example.dddecommerce.infrastructure.repository;

import com.example.dddecommerce.domain.catalog.Product;
import com.example.dddecommerce.domain.catalog.ProductId;
import com.example.dddecommerce.domain.catalog.ProductRepository;
import com.example.dddecommerce.domain.catalog.ProductStatus;
import com.example.dddecommerce.domain.catalog.SkuId;
import com.example.dddecommerce.infrastructure.persistence.converter.ProductConverter;
import com.example.dddecommerce.infrastructure.persistence.jpa.ProductJpaRepository;
import com.example.dddecommerce.infrastructure.persistence.po.ProductPO;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** 商品仓储实现。 */
@Repository
@RequiredArgsConstructor
public class ProductRepositoryImpl implements ProductRepository {

    private final ProductJpaRepository jpa;
    private final EntityManager entityManager;

    @Override
    public void insert(Product product) {
        entityManager.persist(ProductConverter.toPO(product));
    }

    @Override
    public void save(Product product) {
        ProductPO po = jpa.findById(product.getId().value()).orElse(null);
        if (po == null) {
            jpa.save(ProductConverter.toPO(product));
        } else {
            ProductConverter.copy(product, po);
            jpa.save(po);
        }
    }

    @Override
    public Optional<Product> find(ProductId id) {
        return jpa.findById(id.value()).map(ProductConverter::toAggregate);
    }

    @Override
    public Optional<Product> findForUpdate(ProductId id) {
        return jpa.findForUpdate(id.value()).map(ProductConverter::toAggregate);
    }

    @Override
    public Optional<Product> findBySkuId(SkuId id) {
        return jpa.findBySkuId(id.value()).map(ProductConverter::toAggregate);
    }

    @Override
    public List<Product> findOnSale() {
        return jpa.findByStatus(ProductStatus.ON_SALE).stream()
                .map(ProductConverter::toAggregate).toList();
    }
}
