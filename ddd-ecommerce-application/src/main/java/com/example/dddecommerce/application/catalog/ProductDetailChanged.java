package com.example.dddecommerce.application.catalog;

/** 商品详情事务提交后需要失效。 */
public record ProductDetailChanged(String productId) {
}
