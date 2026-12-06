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

/** 商品聚合 ↔ 商品 PO 转换器。 */
public final class ProductConverter {

    private ProductConverter() {
    }

    public static ProductPO toPO(Product product) {
        ProductPO po = new ProductPO();
        po.setProductId(product.getId().value());
        copyScalars(product, po);
        po.setSkus(new ArrayList<>(product.getSkus().stream()
                .map(sku -> toSkuPO(sku, po)).toList()));
        return po;
    }

    /** 更新标量与 SKU 子表（价格可变）。 */
    public static void copy(Product source, ProductPO target) {
        copyScalars(source, target);
        target.getSkus().clear();
        target.getSkus().addAll(source.getSkus().stream()
                .map(sku -> toSkuPO(sku, target)).toList());
    }

    public static Product toAggregate(ProductPO po) {
        var skus = po.getSkus().stream()
                .map(sku -> Sku.reconstitute(new SkuId(sku.getSkuId()), sku.getSpec(), Money.of(sku.getPrice())))
                .toList();
        return Product.reconstitute(new ProductId(po.getProductId()), po.getName(),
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
        skuPO.setProduct(productPO);
        return skuPO;
    }
}
