package com.example.dddecommerce.application.cart;

/** 加入购物车命令。 */
public record AddCartItemCommand(String customerId, String productId, String skuId, int quantity) {
}
