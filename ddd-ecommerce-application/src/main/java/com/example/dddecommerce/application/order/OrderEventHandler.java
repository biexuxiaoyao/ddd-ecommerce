package com.example.dddecommerce.application.order;

import com.example.dddecommerce.domain.order.Order;
import com.example.dddecommerce.domain.order.OrderId;
import com.example.dddecommerce.domain.order.OrderRepository;
import com.example.dddecommerce.domain.payment.event.PaymentSucceededEvent;
import com.example.dddecommerce.domain.shared.ResourceNotFoundException;
import com.example.dddecommerce.domain.shared.event.DomainEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 订单事件监听器——监听【其他上下文】的领域事件，完成跨上下文协作。
 *
 * DDD 要点（事件驱动的上下文映射）：
 * 支付上下文发出 PaymentSucceededEvent → 本监听器把订单置为已支付 →
 * 订单再发出 OrderPaidEvent → 库存上下文扣减库存。
 * 进程内同步事件形成"事件链"；微服务架构下换成 MQ 即为最终一致。
 */
@Component
@RequiredArgsConstructor
public class OrderEventHandler {

    private final OrderRepository orderRepository;
    private final DomainEventPublisher domainEventPublisher;

    /** 支付成功 → 订单已支付。 */
    @EventListener
    @Transactional
    public void on(PaymentSucceededEvent event) {
        Order order = orderRepository.find(OrderId.of(event.getOrderId()))
                .orElseThrow(() -> new ResourceNotFoundException("订单不存在: " + event.getOrderId()));
        order.markPaid(event.getPaidAt());
        orderRepository.save(order);
        domainEventPublisher.publishAll(order.pullDomainEvents());
    }
}
