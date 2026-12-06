package com.example.dddecommerce.domain.catalog;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/** SKU（库存量单位）标识值对象。 */
public record SkuId(String value) {

    private static final AtomicLong SEQ = new AtomicLong();

    public SkuId {
        Objects.requireNonNull(value, "SKU ID不能为空");
    }

    public static SkuId generate() {
        return new SkuId("S" + SEQ.incrementAndGet());
    }

    public static SkuId of(String value) {
        return new SkuId(value);
    }
}
