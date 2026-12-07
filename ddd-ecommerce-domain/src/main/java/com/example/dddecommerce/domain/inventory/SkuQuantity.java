package com.example.dddecommerce.domain.inventory;

import com.example.dddecommerce.domain.shared.DomainException;

/**
 * 库存上下文自己的"SKU+数量"模型。
 * 注意：库存上下文不引用订单上下文的 OrderItemData，只接收原始 SKU ID + 数量——
 * 跨上下文仅以原始标识 + 本地模型交互，避免领域类型耦合。
 */
public record SkuQuantity(String skuId, int quantity) {
    public SkuQuantity {
        if (quantity <= 0) {
            throw new DomainException("锁定数量必须为正数");
        }
    }
}
