package com.example.dddecommerce.domain.catalog;

import com.example.dddecommerce.domain.shared.model.Money;

/** SKU 创建数据（工厂入参）。 */
public record SkuData(String spec, Money price) {
}
