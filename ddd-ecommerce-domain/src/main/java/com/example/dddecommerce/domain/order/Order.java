package com.example.dddecommerce.domain.order;

import com.example.dddecommerce.domain.shared.AggregateRoot;
import com.example.dddecommerce.domain.shared.model.Address;
import com.example.dddecommerce.domain.shared.model.Money;
import com.example.dddecommerce.domain.order.event.OrderCancelledEvent;
import com.example.dddecommerce.domain.order.event.OrderCompletedEvent;
import com.example.dddecommerce.domain.order.event.OrderCreatedEvent;
import com.example.dddecommerce.domain.order.event.OrderPaidEvent;
import com.example.dddecommerce.domain.order.event.OrderShippedEvent;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * 订单聚合根（Aggregate Root）—— 核心域的心脏。
 *
 * DDD 要点（充血模型示范）：
 * 1. 所有业务规则（状态流转、不变量）都封装在聚合内部，应用层只做编排；
 * 2. 状态变更 = 状态机守卫 + 修改状态 + 记录领域事件，三步一体；
 * 3. 构造器包内可见，创建必须经过 OrderFactory（保证复杂创建逻辑集中）；
 * 4. 仓储重建（reconstitute）与业务创建（工厂）是两条独立路径，
 *    重建不触发领域事件。
 */
@Getter
public class Order extends AggregateRoot<OrderId> {

    private final OrderId id;
    private final String customerId;
    private final String sellerId;
    /** 订单项：聚合内部实体，列表不可变对外 */
    private final List<OrderItem> items;
    private final Address shippingAddress;

    private Money totalAmount;
    private OrderStatus status;
    private Instant createdAt;
    private Instant paidAt;
    private Instant shippedAt;
    private Instant completedAt;
    private Instant cancelledAt;
    private String cancelReason;

    /**
     * 包内可见：只能由同包的 OrderFactory 调用（新建聚合，不注册事件）。
     */
    Order(OrderId id, String customerId, String sellerId, List<OrderItem> items, Address shippingAddress) {
        Objects.requireNonNull(id, "订单ID不能为空");
        Objects.requireNonNull(customerId, "买家ID不能为空");
        Objects.requireNonNull(shippingAddress, "收货地址不能为空");
        if (items == null || items.isEmpty()) {
            throw new EmptyOrderException("订单至少要有一个订单项");
        }
        this.id = id;
        this.customerId = customerId;
        this.sellerId = sellerId;
        this.items = List.copyOf(items);
        this.shippingAddress = shippingAddress;
        this.totalAmount = calculateTotalAmount();
        this.status = OrderStatus.CREATED;
        this.createdAt = Instant.now();
    }

    /** 仅供基础设施层仓储重建聚合使用：不校验业务创建路径、不产生领域事件。 */
    public static Order reconstitute(OrderId id, String customerId, String sellerId, List<OrderItem> items,
                                     Address shippingAddress, Money totalAmount, OrderStatus status,
                                     Instant createdAt, Instant paidAt, Instant shippedAt,
                                     Instant completedAt, Instant cancelledAt, String cancelReason) {
        Order order = new Order(id, customerId, sellerId, items, shippingAddress);
        order.totalAmount = totalAmount;
        order.status = status;
        order.createdAt = createdAt;
        order.paidAt = paidAt;
        order.shippedAt = shippedAt;
        order.completedAt = completedAt;
        order.cancelledAt = cancelledAt;
        order.cancelReason = cancelReason;
        return order;
    }

    /** 包内可见：由 OrderFactory 在创建聚合后调用，注册"订单已创建"事件。 */
    void registerCreationEvent(List<OrderItemData> itemData, Instant createdAt) {
        registerEvent(new OrderCreatedEvent(id.value(), customerId,
                List.copyOf(itemData), totalAmount, createdAt));
    }

    public void beginPayment() {
        assertCanTransitionTo(OrderStatus.PAYMENT_PENDING);
        this.status = OrderStatus.PAYMENT_PENDING;
    }

    public void paymentFailed() {
        assertCanTransitionTo(OrderStatus.CREATED);
        this.status = OrderStatus.CREATED;
    }

    /** 支付成功（由"支付成功"领域事件触发）。 */
    public void markPaid(Instant paidAt) {
        assertCanTransitionTo(OrderStatus.PAID);
        this.status = OrderStatus.PAID;
        this.paidAt = paidAt;
        registerEvent(new OrderPaidEvent(id.value(), totalAmount, paidAt, toItemsData()));
    }

    /** 商家发货。 */
    public void ship(Instant shippedAt) {
        assertCanTransitionTo(OrderStatus.SHIPPED);
        this.status = OrderStatus.SHIPPED;
        this.shippedAt = shippedAt;
        registerEvent(new OrderShippedEvent(id.value(), shippedAt));
    }

    /** 买家确认收货。 */
    public void confirmReceipt(Instant completedAt) {
        assertCanTransitionTo(OrderStatus.COMPLETED);
        this.status = OrderStatus.COMPLETED;
        this.completedAt = completedAt;
        registerEvent(new OrderCompletedEvent(id.value(), completedAt));
    }

    /** 取消订单（业务规则校验由 OrderDomainService 通过规约完成，这里只守卫状态机）。 */
    public void cancel(String reason) {
        assertCanTransitionTo(OrderStatus.CANCELLED);
        this.status = OrderStatus.CANCELLED;
        this.cancelledAt = Instant.now();
        this.cancelReason = reason;
        registerEvent(new OrderCancelledEvent(id.value(), customerId, reason, toItemsData()));
    }

    private Money calculateTotalAmount() {
        return items.stream()
                .map(OrderItem::subtotal)
                .reduce(Money::add).orElseGet(Money::zero);
    }

    private void assertCanTransitionTo(OrderStatus target) {
        if (!status.canTransitionTo(target)) {
            throw new InvalidOrderStateException(
                    "订单[" + id.value() + "]不允许从[" + status.getDescription()
                            + "]流转到[" + target.getDescription() + "]");
        }
    }

    private List<OrderItemData> toItemsData() {
        return items.stream()
                .map(item -> new OrderItemData(item.getProductId(), item.getSkuId(),
                        item.getProductName(), item.getUnitPrice(), item.getQuantity()))
                .toList();
    }

    @Override
    public OrderId getId() {
        return id;
    }
}
