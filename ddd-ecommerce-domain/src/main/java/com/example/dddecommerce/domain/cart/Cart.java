package com.example.dddecommerce.domain.cart;

import com.example.dddecommerce.domain.shared.AggregateRoot;
import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.model.Money;
import lombok.Getter;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 购物车聚合根（支撑域上下文）。
 * 一位买家一辆购物车：聚合标识直接复用买家 ID。
 */
@Getter
public class Cart extends AggregateRoot<String> {

    /** 购物车商品种类上限（聚合内不变量示例） */
    private static final int MAX_KINDS = 50;

    /** 聚合标识 = 买家 ID（一位买家一辆购物车） */
    private final String customerId;
    private final List<CartItem> items = new ArrayList<>();

    Cart(String customerId) {
        Objects.requireNonNull(customerId, "买家ID不能为空");
        this.customerId = customerId;
    }

    public static Cart create(String customerId) {
        return new Cart(customerId);
    }

    /** 仅供基础设施层重建聚合使用。 */
    public static Cart reconstitute(String customerId, List<CartItem> items) {
        Cart cart = new Cart(customerId);
        cart.items.addAll(items);
        return cart;
    }

    /** 加入商品：同 SKU 合并数量（聚合内的业务行为）。 */
    public void addItem(CartItemData data) {
        if (!items.isEmpty() && !items.get(0).getUnitPrice().currency().equals(data.unitPrice().currency())) {
            throw new DomainException("购物车仅支持同一币种的商品");
        }
        var existing = items.stream()
                .filter(i -> i.getSkuId().equals(data.skuId()))
                .findFirst();
        existing.ifPresentOrElse(
                item -> item.increaseQuantity(data.quantity()),
                () -> {
                    if (items.size() >= MAX_KINDS) {
                        throw new DomainException("购物车商品种类已达上限（" + MAX_KINDS + "种）");
                    }
                    items.add(new CartItem(data.skuId(), data.productId(),
                            data.productName(), data.unitPrice(), data.quantity()));
                });
    }

    public void changeQuantity(String skuId, int quantity) {
        findItem(skuId).changeQuantity(quantity);
    }

    public void removeItem(String skuId) {
        items.removeIf(item -> item.getSkuId().equals(skuId));
    }

    public void clear() {
        items.clear();
    }

    public Money totalAmount() {
        return items.stream()
                .map(item -> item.getUnitPrice().multiply(item.getQuantity()))
                .reduce(Money::add).orElseGet(Money::zero);
    }

    private CartItem findItem(String skuId) {
        return items.stream()
                .filter(item -> item.getSkuId().equals(skuId))
                .findFirst()
                .orElseThrow(() -> new DomainException("购物车中不存在SKU: " + skuId));
    }

    @Override
    public String getId() {
        return customerId;
    }
}
