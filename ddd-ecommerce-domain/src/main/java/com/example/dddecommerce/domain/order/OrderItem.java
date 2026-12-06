package com.example.dddecommerce.domain.order;

import com.example.dddecommerce.domain.shared.Entity;
import com.example.dddecommerce.domain.shared.model.Money;
import com.example.dddecommerce.domain.shared.model.Quantity;
import lombok.Getter;

/**
 * 订单项——聚合内的【实体】（不是聚合根）。
 *
 * DDD 要点：
 * 1. 有局部标识（SKU ID），在聚合内唯一即可；
 * 2. 外部不能绕过 Order 直接操作订单项（没有公开的仓储，必须经聚合根）；
 * 3. 订单项保存下单时刻的商品快照（名称、价格），商品后续改价不影响历史订单。
 */
@Getter
public class OrderItem extends Entity<String> {

    private final String skuId;
    private final String productId;
    /** 商品名称快照 */
    private final String productName;
    /** 成交单价快照 */
    private final Money unitPrice;
    private final Quantity quantity;

    OrderItem(OrderItemData data) {
        this.skuId = data.skuId();
        this.productId = data.productId();
        this.productName = data.productName();
        this.unitPrice = data.unitPrice();
        this.quantity = data.quantity();
    }

    /** 仅供基础设施层从持久化模型重建聚合使用，业务代码禁止调用。 */
    public static OrderItem reconstitute(String skuId, String productId, String productName,
                                         Money unitPrice, Quantity quantity) {
        return new OrderItem(new OrderItemData(productId, skuId, productName, unitPrice, quantity));
    }

    /** 小计 = 单价 × 数量（行为放在实体上，而非外部 Helper —— 充血模型） */
    public Money subtotal() {
        return unitPrice.multiply(quantity.value());
    }

    @Override
    public String getId() {
        return skuId;
    }
}
