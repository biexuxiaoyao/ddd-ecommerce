package com.example.dddecommerce.infrastructure.persistence.converter;

import com.example.dddecommerce.domain.order.Order;
import com.example.dddecommerce.domain.order.OrderId;
import com.example.dddecommerce.domain.order.OrderItem;
import com.example.dddecommerce.domain.shared.model.Address;
import com.example.dddecommerce.domain.shared.model.Money;
import com.example.dddecommerce.domain.shared.model.Quantity;
import com.example.dddecommerce.infrastructure.persistence.po.OrderItemPO;
import com.example.dddecommerce.infrastructure.persistence.po.OrderPO;

import java.util.List;

/**
 * 订单聚合 ↔ 订单 PO 转换器。
 *
 * DDD 要点：聚合与 PO 的互转是【基础设施层的实现细节】。
 * 聚合永远不知道自己被如何存储；PO 也永远不参与业务规则。
 */
public final class OrderConverter {

    private OrderConverter() {
    }

    /** 新建聚合 → PO（含子表订单项）。 */
    public static OrderPO toPO(Order order) {
        OrderPO po = new OrderPO();
        po.setOrderId(order.getId().value());
        po.setSellerId(order.getSellerId());
        copyScalars(order, po);
        List<OrderItemPO> itemPOs = order.getItems().stream().map(item -> toItemPO(item, po)).toList();
        po.setItems(new java.util.ArrayList<>(itemPOs));
        return po;
    }

    /** 已存在聚合 → 更新已有 PO（订单项创建后不可变，只更新标量字段）。 */
    public static void copy(Order source, OrderPO target) {
        copyScalars(source, target);
    }

    /** PO → 聚合（reconstitute 路径：不触发领域事件）。 */
    public static Order toAggregate(OrderPO po) {
        List<OrderItem> items = po.getItems().stream()
                .map(item -> OrderItem.reconstitute(item.getSkuId(), item.getProductId(),
                        item.getProductName(), Money.of(item.getUnitPrice(), item.getCurrency()), new Quantity(item.getQuantity())))
                .toList();
        Address address = new Address(po.getProvince(), po.getCity(), po.getDistrict(), po.getDetail());
        return Order.reconstitute(new OrderId(po.getOrderId()), po.getCustomerId(), po.getSellerId(), items, address,
                Money.of(po.getTotalAmount(), po.getCurrency()), po.getStatus(), po.getCreatedAt(), po.getPaidAt(),
                po.getShippedAt(), po.getCompletedAt(), po.getCancelledAt(), po.getCancelReason());
    }

    private static void copyScalars(Order order, OrderPO po) {
        po.setCustomerId(order.getCustomerId());
        po.setProvince(order.getShippingAddress().province());
        po.setCity(order.getShippingAddress().city());
        po.setDistrict(order.getShippingAddress().district());
        po.setDetail(order.getShippingAddress().detail());
        po.setTotalAmount(order.getTotalAmount().amount());
        po.setCurrency(order.getTotalAmount().currencyCode());
        po.setStatus(order.getStatus());
        po.setCreatedAt(order.getCreatedAt());
        po.setPaidAt(order.getPaidAt());
        po.setShippedAt(order.getShippedAt());
        po.setCompletedAt(order.getCompletedAt());
        po.setCancelledAt(order.getCancelledAt());
        po.setCancelReason(order.getCancelReason());
    }

    private static OrderItemPO toItemPO(OrderItem item, OrderPO orderPO) {
        OrderItemPO itemPO = new OrderItemPO();
        itemPO.setSkuId(item.getSkuId());
        itemPO.setProductId(item.getProductId());
        itemPO.setProductName(item.getProductName());
        itemPO.setUnitPrice(item.getUnitPrice().amount());
        itemPO.setCurrency(item.getUnitPrice().currencyCode());
        itemPO.setQuantity(item.getQuantity().value());
        itemPO.setOrder(orderPO);
        return itemPO;
    }
}
