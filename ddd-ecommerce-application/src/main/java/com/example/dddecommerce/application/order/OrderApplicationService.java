package com.example.dddecommerce.application.order;

import com.example.dddecommerce.application.access.CommerceAccess;
import com.example.dddecommerce.application.observation.TradeMetrics;
import com.example.dddecommerce.domain.inventory.InsufficientStockException;
import com.example.dddecommerce.domain.order.Order;
import com.example.dddecommerce.domain.order.OrderId;
import com.example.dddecommerce.domain.order.OrderDomainService;
import com.example.dddecommerce.domain.order.OrderRepository;
import com.example.dddecommerce.domain.order.OrderStatus;
import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.ResourceNotFoundException;
import com.example.dddecommerce.domain.shared.event.DomainEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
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
@Slf4j
public class OrderApplicationService {

    private final OrderRepository orderRepository;
    private final CheckoutStore checkoutStore;
    private final TradeMetrics metrics;
    private final OrderCheckout checkout;
    private final OrderDomainService orderDomainService;
    private final DomainEventPublisher domainEventPublisher;
    private final CommerceAccess access;

    /** 下单入口，买家的锁定行在进入下单事务前准备好。 */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public String placeOrder(PlaceOrderCommand command, String idempotencyKey) {
        long started = System.nanoTime();
        String outcome = "error";
        try {
            access.requireBuyer(command.customerId());
            if (command.customerId() == null || command.customerId().isBlank() || command.customerId().length() > 64) {
                throw new DomainException("买家 ID 必须为 1 到 64 个字符");
            }
            checkoutStore.ensureBuyer(command.customerId());
            var result = checkout.place(command, idempotencyKey);
            outcome = result.replayed() ? "replayed" : "created";
            log.info("下单完成 orderId={} outcome={}", result.orderId(), outcome);
            return result.orderId();
        } catch (InsufficientStockException exception) {
            outcome = "out_of_stock";
            throw exception;
        } catch (DomainException exception) {
            outcome = "rejected";
            throw exception;
        } finally {
            metrics.checkout(outcome, started);
        }
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public String placeOrder(PlaceOrderCommand command) {
        return placeOrder(command, null);
    }
    /** 用例：取消订单。 */
    @Transactional
    public void cancelOrder(String orderId, String reason) {
        Order order = loadOrder(orderId);
        access.requireBuyer(order.getCustomerId());
        // 业务规则：规约 + 领域服务
        orderDomainService.assertCancellable(order);
        cancel(order, reason);
        log.info("受理订单取消 orderId={}", orderId);
    }

    @Transactional(readOnly = true)
    public List<OrderId> findExpiredCandidates(Instant cutoff, int limit) {
        return orderRepository.findUnpaidCreatedBy(cutoff, limit);
    }

    /** 重新取得订单行锁，复查扫描后可能变化的状态。 */
    @Transactional
    public boolean cancelIfExpired(OrderId id, Instant cutoff) {
        var candidate = orderRepository.findForUpdate(id);
        if (candidate.isEmpty()) {
            return false;
        }
        Order order = candidate.orElseThrow();
        if (order.getStatus() != OrderStatus.CREATED || order.getCreatedAt().isAfter(cutoff)) {
            return false;
        }
        cancel(order, "支付超时自动关闭");
        return true;
    }

    private void cancel(Order order, String reason) {
        order.cancel(reason);
        orderRepository.save(order);
        // 同事务释放库存并登记退款意图。
        domainEventPublisher.publishAll(order.pullDomainEvents());
    }

    /** 用例：商家发货。 */
    @Transactional
    public void shipOrder(String orderId) {
        Order order = loadOrder(orderId);
        access.requireSeller(order.getSellerId());
        order.ship(Instant.now());
        orderRepository.save(order);
        domainEventPublisher.publishAll(order.pullDomainEvents());
    }

    /** 用例：买家确认收货。 */
    @Transactional
    public void confirmReceipt(String orderId) {
        Order order = loadOrder(orderId);
        access.requireBuyer(order.getCustomerId());
        order.confirmReceipt(Instant.now());
        orderRepository.save(order);
        domainEventPublisher.publishAll(order.pullDomainEvents());
    }

    private Order loadOrder(String orderId) {
        return orderRepository.findForUpdate(OrderId.of(orderId))
                .orElseThrow(() -> new ResourceNotFoundException("订单不存在: " + orderId));
    }
}
