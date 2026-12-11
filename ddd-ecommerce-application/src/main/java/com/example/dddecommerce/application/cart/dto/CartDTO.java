package com.example.dddecommerce.application.cart.dto;

import com.example.dddecommerce.domain.cart.Cart;

import java.util.List;

/** 购物车查询结果。 */
public record CartDTO(String customerId, List<CartItemDTO> items, String totalAmount) {

    /**
     * 紧凑构造器里做防御性拷贝：record 的访问器直接返回字段，
     * 不拷贝的话调用方拿到的就是同一个可变 List，可以对返回值做 add/clear。
     * 保留 null 语义（null 仍然是 null），避免改变既有行为。
     */
    public CartDTO {
        items = items == null ? null : List.copyOf(items);
    }

    public static CartDTO from(Cart cart) {
        return new CartDTO(cart.getId(), cart.getItems().stream().map(CartItemDTO::from).toList(),
                cart.totalAmount().toString());
    }
}
