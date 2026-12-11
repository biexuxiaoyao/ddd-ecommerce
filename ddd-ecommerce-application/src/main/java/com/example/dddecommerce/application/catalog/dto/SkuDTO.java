package com.example.dddecommerce.application.catalog.dto;

import com.example.dddecommerce.domain.catalog.Sku;

/** SKU 查询结果。 */
public record SkuDTO(String skuId, String spec, String price, String currency, long priceMinor) {

    public static SkuDTO from(Sku sku) {
        var price = sku.getPrice();
        return new SkuDTO(sku.getId().value(), sku.getSpec(), price.toString(), price.currencyCode(), price.minorUnits());
    }
}
