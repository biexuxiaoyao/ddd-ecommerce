package com.example.dddecommerce.application.cart;

/** 修改购物车条目数量命令。 */
public record UpdateCartItemCommand(String customerId, String skuId, int quantity) {
}
