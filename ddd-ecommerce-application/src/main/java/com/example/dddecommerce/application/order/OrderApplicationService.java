package com.example.dddecommerce.application.order;

import com.example.dddecommerce.domain.order.Order;
import com.example.dddecommerce.domain.order.OrderFactory;
import com.example.dddecommerce.domain.order.OrderId;
import com.example.dddecommerce.domain.order.OrderItemData;
import com.example.dddecommerce.domain.order.OrderDomainService;
import com.example.dddecommerce.domain.order.OrderRepository;
import com.example.dddecommerce.domain.order.ProductCatalogPort;
import com.example.dddecommerce.domain.order.ProductSnapshot;
import com.example.dddecommerce.domain.shared.ResourceNotFoundException;
import com.example.dddecommerce.domain.shared.event.DomainEventPublisher;
import com.example.dddecommerce.domain.shared.model.Address;
import com.example.dddecommerce.domain.shared.model.Quantity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * 订单应用服务（Application Service）。
 *
 * DDD 要点——应用层的职责边界（编排，而非业务规则）：
 * 1. 接收命令对象，做参数校验；
 * 2. 以【聚合】为单位加载与保存领域对象；
 * 3. 调用领域服务/聚合完成业务（业务规则在领域层）；
 * 4. 维护事务边界（一个事务一个用例）；
 * 5. 保存成功后发布聚合收集的领域事件。
 * 应用服务本身【不写业务规则】——这是与"事务脚本/Service 泥球"的本质区别。
 */
@Service
@RequiredArgsConstructor
public class OrderApplicationService {

    private final OrderRepository orderRepository;
    private final OrderFactory orderFactory;
    private final OrderDomainService orderDomainService;
    private final ProductCatalogPort productCatalogPort;
    private final DomainEventPublisher domainEventPublisher;

    /** 用例：买家下单。 */
    @Transactional
    public String placeOrder(PlaceOrderCommand command) {
        // 1. 经防腐层获取商品快照（价格以服务端商品上下文为准，不信任客户端）
        List<OrderItemData> itemData = command.items().stream().map(item -> {
            ProductSnapshot snapshot = productCatalogPort.getSnapshot(item.productId(), item.skuId());
            return new OrderItemData(snapshot.productId(), snapshot.skuId(),
                    snapshot.productName(), snapshot.price(), new Quantity(item.quantity()));
        }).toList();
        // 2. 跨聚合业务规则校验（领域服务）
        orderDomainService.assertCustomerCanPlaceOrder(command.customerId());
        // 3. 工厂创建聚合
        Order order = orderFactory.create(command.customerId(),
                new Address(command.province(), command.city(), command.district(), command.detail()),
                itemData);
        // 4. 保存聚合（聚合 = 事务一致性边界）
        orderRepository.save(order);
        // 5. 发布聚合收集的领域事件（OrderCreatedEvent → 库存上下文锁定库存）
        domainEventPublisher.publishAll(order.pullDomainEvents());
        return order.getId().value();
    }

    /** 用例：取消订单。 */
    @Transactional
    public void cancelOrder(String orderId, String reason) {
        Order order = loadOrder(orderId);
        // 业务规则：规约 + 领域服务
        orderDomainService.assertCancellable(order);
        order.cancel(reason);
        orderRepository.save(order);
        // OrderCancelledEvent → 库存上下文释放库存、支付上下文发起退款（补偿流程）
        domainEventPublisher.publishAll(order.pullDomainEvents());
    }

    /** 用例：商家发货。 */
    @Transactional
    public void shipOrder(String orderId) {
        Order order = loadOrder(orderId);
        order.ship(Instant.now());
        orderRepository.save(order);
        domainEventPublisher.publishAll(order.pullDomainEvents());
    }

    /** 用例：买家确认收货。 */
    @Transactional
    public void confirmReceipt(String orderId) {
        Order order = loadOrder(orderId);
        order.confirmReceipt(Instant.now());
        orderRepository.save(order);
        domainEventPublisher.publishAll(order.pullDomainEvents());
    }

    private Order loadOrder(String orderId) {
        return orderRepository.find(OrderId.of(orderId))
                .orElseThrow(() -> new ResourceNotFoundException("订单不存在: " + orderId));
    }
}
