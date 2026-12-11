package com.example.dddecommerce.application.catalog;

/** 创建商品命令中的 SKU。 */
public record SkuCommand(String spec, String price, String currency) {
}
