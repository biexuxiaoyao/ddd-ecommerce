package com.example.dddecommerce.domain.catalog;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/** 商品标识值对象。演示环境使用自增序号（生产环境应替换为分布式 ID）。 */
public record ProductId(String value) {

    private static final AtomicLong SEQ = new AtomicLong();

    public ProductId {
        Objects.requireNonNull(value, "商品ID不能为空");
    }

    public static ProductId generate() {
        return new ProductId("P" + SEQ.incrementAndGet());
    }

    public static ProductId of(String value) {
        return new ProductId(value);
    }
}
