package com.example.dddecommerce.domain.cart;

import com.example.dddecommerce.domain.shared.model.Money;

/** 购物车条目数据（应用层组装后传入聚合）。 */
public record CartItemData(String productId, String skuId, String productName,
                           Money unitPrice, int quantity) {
}
