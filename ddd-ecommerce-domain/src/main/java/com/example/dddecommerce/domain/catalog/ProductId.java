package com.example.dddecommerce.domain.catalog;

import java.util.Objects;

/** 商品标识值对象，保留对历史商品号的读取。 */
public record ProductId(String value) {

    public ProductId {
        Objects.requireNonNull(value, "商品ID不能为空");
    }

    public static ProductId generate() {
        return new ProductId(CatalogId.generate("P-"));
    }

    public static ProductId of(String value) {
        return new ProductId(value);
    }
}
