package com.example.dddecommerce.infrastructure.acl;

import com.example.dddecommerce.domain.catalog.Product;
import com.example.dddecommerce.domain.catalog.ProductId;
import com.example.dddecommerce.domain.catalog.ProductRepository;
import com.example.dddecommerce.domain.catalog.Sku;
import com.example.dddecommerce.domain.catalog.SkuId;
import com.example.dddecommerce.domain.order.ProductCatalogPort;
import com.example.dddecommerce.domain.order.ProductSnapshot;
import com.example.dddecommerce.domain.shared.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 商品目录防腐层适配器（Anti-Corruption Layer Adapter）。
 *
 * DDD 要点：
 * 1. 实现【订单上下文】定义的端口 ProductCatalogPort；
 * 2. 内部访问商品上下文的 ProductRepository，并把商品聚合翻译为订单上下文
 *    自己的 ProductSnapshot 模型 —— 商品模型的任何变化都被隔离在这层之内；
 * 3. 商品上下文的业务规则（在售校验）在商品聚合内完成，保持规则归属清晰。
 */
@Component
@RequiredArgsConstructor
public class ProductCatalogAdapter implements ProductCatalogPort {

    private final ProductRepository productRepository;

    @Override
    public ProductSnapshot getSnapshot(String productId, String skuId) {
        Product product = productRepository.find(ProductId.of(productId))
                .orElseThrow(() -> new ResourceNotFoundException("商品不存在: " + productId));
        Sku sku = product.findSku(SkuId.of(skuId))
                .orElseThrow(() -> new ResourceNotFoundException("SKU不存在: " + skuId));
        product.assertOnSale();
        return new ProductSnapshot(product.getId().value(), sku.getId().value(),
                product.getName(), sku.getPrice(), product.getSellerId());
    }
}
