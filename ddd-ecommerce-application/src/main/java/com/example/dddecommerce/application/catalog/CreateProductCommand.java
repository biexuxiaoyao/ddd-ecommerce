package com.example.dddecommerce.application.catalog;

import java.util.List;

/** 创建商品命令。 */
public record CreateProductCommand(String name, String description, List<SkuCommand> skus) {

    /** 命令也是不可变的输入快照，拷贝一份避免调用方在编排过程中改动。 */
    public CreateProductCommand {
        skus = skus == null ? null : List.copyOf(skus);
    }
}
