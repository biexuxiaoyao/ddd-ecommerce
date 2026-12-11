package com.example.dddecommerce.domain.catalog;

import java.util.Objects;

/** SKU（库存量单位）标识值对象。 */
public record SkuId(String value) {

    public SkuId {
        Objects.requireNonNull(value, "SKU ID不能为空");
    }

    public static SkuId generate() {
        return new SkuId(CatalogId.generate("S-"));
    }

    public static SkuId of(String value) {
        return new SkuId(value);
    }
}
