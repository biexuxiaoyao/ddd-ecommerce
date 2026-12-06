package com.example.dddecommerce.domain.catalog;

import com.example.dddecommerce.domain.catalog.event.ProductCreatedEvent;
import com.example.dddecommerce.domain.shared.DomainException;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 商品工厂：负责商品+SKU 的组装、生成标识、注册创建事件。 */
public class ProductFactory {

    public Product create(String name, String description, List<SkuData> skuData) {
        if (skuData == null || skuData.isEmpty()) {
            throw new DomainException("商品至少要有一个SKU");
        }
        Set<String> specs = new HashSet<>();
        for (SkuData data : skuData) {
            if (!specs.add(data.spec())) {
                throw new DomainException("商品SKU规格不能重复: " + data.spec());
            }
        }
        List<Sku> skus = skuData.stream()
                .map(d -> new Sku(SkuId.generate(), d.spec(), d.price()))
                .toList();
        Product product = new Product(ProductId.generate(), name, description, skus);
        product.registerCreationEvent();
        return product;
    }
}
