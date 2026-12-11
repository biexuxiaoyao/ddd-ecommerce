package com.example.dddecommerce.domain.order;

import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.model.Address;

import java.time.Instant;
import java.util.List;

/**
 * 订单工厂（Factory）。
 *
 * DDD 要点：
 * 1. 当创建聚合的逻辑复杂（校验、组装子对象、生成标识）时，
 *    把"创建"从"使用"中分离出来，应用层不必关心组装细节；
 * 2. 聚合的"创建事件"也由工厂统一注册，保证创建路径唯一。
 */
public class OrderFactory {

    /**
     * @param customerId      买家 ID
     * @param shippingAddress 收货地址
     * @param itemData        订单项快照数据（名称/价格来自商品上下文的快照，见 ProductCatalogPort）
     */
    public Order create(String customerId, Address shippingAddress, List<OrderItemData> itemData) {
        return create(customerId, null, shippingAddress, itemData);
    }

    public Order create(String customerId, String sellerId, Address shippingAddress, List<OrderItemData> itemData) {
        if (itemData == null || itemData.isEmpty()) {
            throw new EmptyOrderException("订单至少要有一个订单项");
        }
        if (itemData.stream().map(OrderItemData::skuId).distinct().count() != itemData.size()) {
            throw new DomainException("同一订单不能包含重复的 SKU");
        }
        List<OrderItem> items = itemData.stream().map(OrderItem::new).toList();
        Order order = new Order(OrderId.generate(), customerId, sellerId, items, shippingAddress);
        // 聚合创建事件由工厂触发注册（与仓储重建路径分离）
        order.registerCreationEvent(itemData, Instant.now());
        return order;
    }
}
