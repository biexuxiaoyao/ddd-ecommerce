package com.example.dddecommerce.application.catalog;

import com.example.dddecommerce.application.catalog.dto.ProductDTO;
import com.example.dddecommerce.domain.catalog.Product;
import com.example.dddecommerce.domain.catalog.ProductFactory;
import com.example.dddecommerce.domain.catalog.ProductId;
import com.example.dddecommerce.domain.catalog.ProductRepository;
import com.example.dddecommerce.domain.catalog.SkuData;
import com.example.dddecommerce.domain.shared.ResourceNotFoundException;
import com.example.dddecommerce.domain.shared.event.DomainEventPublisher;
import com.example.dddecommerce.domain.shared.model.Money;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 商品应用服务（命令侧）。 */
@Service
@RequiredArgsConstructor
public class ProductApplicationService {

    private final ProductRepository productRepository;
    private final ProductFactory productFactory;
    private final DomainEventPublisher domainEventPublisher;

    /** 用例：商家创建商品。 */
    @Transactional
    public String createProduct(CreateProductCommand command) {
        List<SkuData> skuData = command.skus().stream()
                .map(sku -> new SkuData(sku.spec(), Money.ofYuan(sku.price())))
                .toList();
        Product product = productFactory.create(command.name(), command.description(), skuData);
        productRepository.save(product);
        domainEventPublisher.publishAll(product.pullDomainEvents());
        return product.getId().value();
    }

    /** 用例：商家下架商品。 */
    @Transactional
    public void offShelf(String productId) {
        Product product = loadProduct(productId);
        product.offShelf();
        productRepository.save(product);
        domainEventPublisher.publishAll(product.pullDomainEvents());
    }

    /** 用例：商家上架商品。 */
    @Transactional
    public void onShelf(String productId) {
        Product product = loadProduct(productId);
        product.onShelf();
        productRepository.save(product);
        domainEventPublisher.publishAll(product.pullDomainEvents());
    }

    private Product loadProduct(String productId) {
        return productRepository.find(ProductId.of(productId))
                .orElseThrow(() -> new ResourceNotFoundException("商品不存在: " + productId));
    }
}
