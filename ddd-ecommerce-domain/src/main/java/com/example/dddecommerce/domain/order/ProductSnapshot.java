package com.example.dddecommerce.domain.order;

import com.example.dddecommerce.domain.shared.model.Money;

import java.util.Objects;

/**
 * 商品快照值对象（订单上下文自己的模型）。
 *
 * DDD 要点：订单上下文不直接复用商品上下文的 Product 聚合，
 * 而是定义自己需要的最小快照模型 —— 每个限界上下文都拥有"自己的模型"。
 */
public record ProductSnapshot(String productId, String skuId, String productName, Money price, String sellerId) {

    public ProductSnapshot {
        Objects.requireNonNull(productId, "商品ID不能为空");
        Objects.requireNonNull(skuId, "SKU ID不能为空");
        Objects.requireNonNull(productName, "商品名称不能为空");
        Objects.requireNonNull(price, "价格不能为空");
    }
}
