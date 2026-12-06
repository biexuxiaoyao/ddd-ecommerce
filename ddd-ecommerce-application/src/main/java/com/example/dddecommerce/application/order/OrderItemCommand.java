package com.example.dddecommerce.application.order;

/** 下单命令中的订单项。 */
public record OrderItemCommand(String productId, String skuId, int quantity) {
}
