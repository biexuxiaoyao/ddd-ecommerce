package com.example.dddecommerce.application.payment;

/** 发起支付命令。 */
public record PayOrderCommand(String orderId, String channel) {
}
