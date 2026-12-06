package com.example.dddecommerce.application.catalog.dto;

import com.example.dddecommerce.domain.catalog.Sku;

/** SKU 查询结果。 */
public record SkuDTO(String skuId, String spec, String price) {

    public static SkuDTO from(Sku sku) {
        return new SkuDTO(sku.getId().value(), sku.getSpec(), sku.getPrice().toString());
    }
}
