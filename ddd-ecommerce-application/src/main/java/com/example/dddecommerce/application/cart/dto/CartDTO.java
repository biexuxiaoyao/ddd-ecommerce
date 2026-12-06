package com.example.dddecommerce.application.cart.dto;

import com.example.dddecommerce.domain.cart.Cart;

import java.util.List;

/** 购物车查询结果。 */
public record CartDTO(String customerId, List<CartItemDTO> items, String totalAmount) {

    public static CartDTO from(Cart cart) {
        return new CartDTO(cart.getId(), cart.getItems().stream().map(CartItemDTO::from).toList(),
                cart.totalAmount().toString());
    }
}
