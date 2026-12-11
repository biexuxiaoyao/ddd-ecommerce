package com.example.dddecommerce.infrastructure.persistence.converter;

import com.example.dddecommerce.domain.catalog.Product;
import com.example.dddecommerce.domain.catalog.ProductId;
import com.example.dddecommerce.domain.catalog.ProductStatus;
import com.example.dddecommerce.domain.catalog.Sku;
import com.example.dddecommerce.domain.catalog.SkuId;
import com.example.dddecommerce.domain.shared.model.Money;
import com.example.dddecommerce.infrastructure.persistence.po.ProductPO;
import com.example.dddecommerce.infrastructure.persistence.po.SkuPO;

import java.util.ArrayList;
import java.util.LinkedHashMap;

/** 商品聚合 ↔ 商品 PO 转换器。 */
public final class ProductConverter {

    private ProductConverter() {
    }

    public static ProductPO toPO(Product product) {
        ProductPO po = new ProductPO();
        po.setProductId(product.getId().value());
        po.setSellerId(product.getSellerId());
        copyScalars(product, po);
        po.setSkus(new ArrayList<>(product.getSkus().stream()
                .map(sku -> toSkuPO(sku, po)).toList()));
        return po;
    }

    /** 更新标量与 SKU 子表（价格可变）。 */
    public static void copy(Product source, ProductPO target) {
        copyScalars(source, target);
        var remaining = new LinkedHashMap<String, Sku>();
        source.getSkus().forEach(sku -> remaining.put(sku.getId().value(), sku));
        target.getSkus().removeIf(sku -> !remaining.containsKey(sku.getSkuId()));
        for (SkuPO sku : target.getSkus()) {
            var data = remaining.remove(sku.getSkuId());
            sku.setSpec(data.getSpec());
            sku.setPrice(data.getPrice().amount());
            sku.setCurrency(data.getPrice().currencyCode());
        }
        remaining.values().forEach(sku -> target.getSkus().add(toSkuPO(sku, target)));
    }

    public static Product toAggregate(ProductPO po) {
        var skus = po.getSkus().stream()
                .map(sku -> Sku.reconstitute(new SkuId(sku.getSkuId()), sku.getSpec(), Money.of(sku.getPrice(), sku.getCurrency())))
                .toList();
        return Product.reconstitute(new ProductId(po.getProductId()), po.getSellerId(), po.getName(),
                po.getDescription(), po.getStatus(), skus);
    }

    private static void copyScalars(Product product, ProductPO po) {
        po.setName(product.getName());
        po.setDescription(product.getDescription());
        po.setStatus(product.getStatus());
    }

    private static SkuPO toSkuPO(Sku sku, ProductPO productPO) {
        SkuPO skuPO = new SkuPO();
        skuPO.setSkuId(sku.getId().value());
        skuPO.setSpec(sku.getSpec());
        skuPO.setPrice(sku.getPrice().amount());
        skuPO.setCurrency(sku.getPrice().currencyCode());
        skuPO.setProduct(productPO);
        return skuPO;
    }
}
