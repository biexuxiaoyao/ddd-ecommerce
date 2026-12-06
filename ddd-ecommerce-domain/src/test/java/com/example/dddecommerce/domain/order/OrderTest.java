package com.example.dddecommerce.domain.order;

import com.example.dddecommerce.domain.order.event.OrderCreatedEvent;
import com.example.dddecommerce.domain.order.event.OrderPaidEvent;
import com.example.dddecommerce.domain.shared.event.DomainEvent;
import com.example.dddecommerce.domain.shared.model.Address;
import com.example.dddecommerce.domain.shared.model.Money;
import com.example.dddecommerce.domain.shared.model.Quantity;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 订单聚合单元测试：验证状态机、不变量、领域事件与取消规约。
 * 全程无 Spring、无数据库 —— 聚合是"可独立测试"的最小业务单元。
 */
class OrderTest {

    private final OrderFactory factory = new OrderFactory();
    private final Address address = new Address("广东省", "深圳市", "南山区", "科技园路1号");

    private Order newOrder() {
        return factory.create("user-001", address, List.of(
                new OrderItemData("P1", "S1", "iPhone 15", Money.ofYuan("5999.00"), new Quantity(1)),
                new OrderItemData("P2", "S2", "保温杯", Money.ofYuan("99.00"), new Quantity(3))));
    }

    @Test
    void 创建订单_计算总价并注册创建事件() {
        Order order = newOrder();
        assertEquals(OrderStatus.CREATED, order.getStatus());
        assertEquals(Money.ofYuan("6296.00"), order.getTotalAmount()); // 5999 + 99*3
        assertEquals(2, order.getItems().size());
        List<DomainEvent> events = order.pullDomainEvents();
        assertEquals(1, events.size());
        assertTrue(events.get(0) instanceof OrderCreatedEvent);
    }

    @Test
    void 待支付订单可以支付_并注册已支付事件() {
        Order order = newOrder();
        order.pullDomainEvents();
        order.markPaid(Instant.now());
        assertEquals(OrderStatus.PAID, order.getStatus());
        assertEquals(1, order.pullDomainEvents().size());
    }

    @Test
    void 已取消订单不能再支付_状态机守卫() {
        Order order = newOrder();
        order.pullDomainEvents();
        order.cancel("不想要了");
        assertThrows(InvalidOrderStateException.class, () -> order.markPaid(Instant.now()));
    }

    @Test
    void 已发货订单不能再取消() {
        Order order = newOrder();
        order.pullDomainEvents();
        order.markPaid(Instant.now());
        order.ship(Instant.now());
        assertThrows(InvalidOrderStateException.class, () -> order.cancel("理由"));
    }

    @Test
    void 已支付超过24小时的订单不满足取消规约() {
        Order order = newOrder();
        order.pullDomainEvents();
        order.markPaid(Instant.now());
        Clock clock25hLater = Clock.fixed(Instant.now().plus(Duration.ofHours(25)), ZoneId.systemDefault());
        assertFalse(new OrderCancellationPolicy(clock25hLater).isSatisfiedBy(order));
        Clock clock23hLater = Clock.fixed(Instant.now().plus(Duration.ofHours(23)), ZoneId.systemDefault());
        assertTrue(new OrderCancellationPolicy(clock23hLater).isSatisfiedBy(order));
    }

    @Test
    void 待支付订单随时可取消() {
        Order order = newOrder();
        order.pullDomainEvents();
        assertTrue(new OrderCancellationPolicy(Clock.systemDefaultZone()).isSatisfiedBy(order));
    }

    @Test
    void 事件在pull之后被清空_避免重复发布() {
        Order order = newOrder();
        assertEquals(1, order.pullDomainEvents().size());
        assertEquals(0, order.pullDomainEvents().size());
    }
}
