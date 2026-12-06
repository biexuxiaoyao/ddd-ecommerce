package com.example.dddecommerce.application.cart.dto;

import com.example.dddecommerce.domain.cart.CartItem;
import com.example.dddecommerce.domain.shared.model.Money;

/** 购物车条目查询结果。 */
public record CartItemDTO(String productId, String skuId, String productName,
                          String unitPrice, int quantity, String subtotal) {

    public static CartItemDTO from(CartItem item) {
        return new CartItemDTO(item.getProductId(), item.getSkuId(), item.getProductName(),
                item.getUnitPrice().toString(), item.getQuantity(),
                item.getUnitPrice().multiply(item.getQuantity()).toString());
    }
}
