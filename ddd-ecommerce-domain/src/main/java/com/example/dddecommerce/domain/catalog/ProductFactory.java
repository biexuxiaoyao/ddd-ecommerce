package com.example.dddecommerce.domain.catalog;

import com.example.dddecommerce.domain.catalog.event.ProductCreatedEvent;
import com.example.dddecommerce.domain.shared.DomainException;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/** 商品工厂：负责商品+SKU 的组装、生成标识、注册创建事件。 */
public class ProductFactory {

    public Product create(String name, String description, List<SkuData> skuData) {
        return create(null, name, description, skuData);
    }

    public Product create(String sellerId, String name, String description, List<SkuData> skuData) {
        return create(ProductId.generate(), sellerId, name, description, skuData, SkuId::generate);
    }

    /** 导入受控的演示数据时可使用预分配的标识。 */
    public Product create(ProductId id, String sellerId, String name, String description, List<SkuData> skuData,
                          Supplier<SkuId> skuIds) {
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
                .map(d -> new Sku(skuIds.get(), d.spec(), d.price()))
                .toList();
        Product product = new Product(id, sellerId, name, description, skus);
        product.registerCreationEvent();
        return product;
    }
}
