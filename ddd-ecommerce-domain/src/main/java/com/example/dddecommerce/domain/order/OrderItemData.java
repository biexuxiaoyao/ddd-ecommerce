package com.example.dddecommerce.domain.order;

import com.example.dddecommerce.domain.shared.model.Money;
import com.example.dddecommerce.domain.shared.model.Quantity;

import java.util.Objects;

/**
 * 订单项数据（工厂入参 & 领域事件载荷）。
 * 注意：里面是【商品快照】（名称/下单时价格），而不是对商品聚合的引用 ——
 * 聚合之间只通过 ID 关联，并保存必要快照（见 README"关键设计决策"）。
 */
public record OrderItemData(String productId, String skuId, String productName,
                            Money unitPrice, Quantity quantity) {

    public OrderItemData {
        Objects.requireNonNull(productId, "商品ID不能为空");
        Objects.requireNonNull(skuId, "SKU ID不能为空");
        Objects.requireNonNull(productName, "商品名称不能为空");
        Objects.requireNonNull(unitPrice, "单价不能为空");
        Objects.requireNonNull(quantity, "数量不能为空");
    }
}
