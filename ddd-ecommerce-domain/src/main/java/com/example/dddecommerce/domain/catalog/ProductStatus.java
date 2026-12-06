package com.example.dddecommerce.domain.catalog;

/** 商品上下架状态。 */
public enum ProductStatus {

    ON_SALE("在售"),
    OFF_SALE("已下架");

    private final String description;

    ProductStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
