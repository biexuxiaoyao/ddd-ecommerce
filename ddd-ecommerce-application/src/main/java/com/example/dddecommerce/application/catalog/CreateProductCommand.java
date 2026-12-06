package com.example.dddecommerce.application.catalog;

import java.util.List;

/** 创建商品命令。 */
public record CreateProductCommand(String name, String description, List<SkuCommand> skus) {
}
