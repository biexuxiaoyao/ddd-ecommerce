package com.example.dddecommerce.application.order.dto;

import com.example.dddecommerce.domain.order.OrderItem;
import com.example.dddecommerce.domain.shared.model.Money;

/** 订单项查询结果（DTO 属于应用层，是接口层与领域层之间的防腐翻译）。 */
public record OrderItemDTO(String productId, String productName, String skuId,
                           String unitPrice, int quantity, String subtotal) {

    public static OrderItemDTO from(OrderItem item) {
        return new OrderItemDTO(item.getProductId(), item.getProductName(), item.getSkuId(),
                item.getUnitPrice().toString(), item.getQuantity().value(), item.subtotal().toString());
    }
}
