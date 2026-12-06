package com.example.dddecommerce.domain.cart;

import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.Entity;
import com.example.dddecommerce.domain.shared.model.Money;
import lombok.Getter;

import java.util.Objects;

/**
 * 购物车条目——购物车聚合内的实体（局部标识=SKU ID）。
 * 保存加入购物车时刻的商品快照（名称/价格），下单时以购物车内容为参考。
 */
@Getter
public class CartItem extends Entity<String> {

    /** 单 SKU 数量上限 */
    private static final int MAX_QUANTITY_PER_SKU = 99;

    private final String skuId;
    private final String productId;
    private final String productName;
    private final Money unitPrice;
    private int quantity;

    CartItem(String skuId, String productId, String productName, Money unitPrice, int quantity) {
        Objects.requireNonNull(skuId, "SKU ID不能为空");
        Objects.requireNonNull(productId, "商品ID不能为空");
        Objects.requireNonNull(productName, "商品名称不能为空");
        Objects.requireNonNull(unitPrice, "单价不能为空");
        if (quantity <= 0 || quantity > MAX_QUANTITY_PER_SKU) {
            throw new DomainException("单个SKU数量须在1~" + MAX_QUANTITY_PER_SKU + "之间: " + quantity);
        }
        this.skuId = skuId;
        this.productId = productId;
        this.productName = productName;
        this.unitPrice = unitPrice;
        this.quantity = quantity;
    }

    /** 仅供基础设施层重建聚合使用。 */
    public static CartItem reconstitute(String skuId, String productId, String productName,
                                        Money unitPrice, int quantity) {
        return new CartItem(skuId, productId, productName, unitPrice, quantity);
    }

    void increaseQuantity(int amount) {
        changeQuantity(this.quantity + amount);
    }

    void changeQuantity(int quantity) {
        if (quantity <= 0 || quantity > MAX_QUANTITY_PER_SKU) {
            throw new DomainException("单个SKU数量须在1~" + MAX_QUANTITY_PER_SKU + "之间: " + quantity);
        }
        this.quantity = quantity;
    }

    @Override
    public String getId() {
        return skuId;
    }
}
