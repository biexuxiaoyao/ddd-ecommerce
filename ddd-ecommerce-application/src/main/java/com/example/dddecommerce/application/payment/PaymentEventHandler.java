package com.example.dddecommerce.application.payment;

import com.example.dddecommerce.domain.order.event.OrderCancelledEvent;
import com.example.dddecommerce.domain.payment.Payment;
import com.example.dddecommerce.domain.payment.PaymentStatus;
import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.payment.PaymentRepository;
import com.example.dddecommerce.domain.payment.gateway.PaymentGateway;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayRequest;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayResponse;
import com.example.dddecommerce.domain.shared.event.DomainEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 支付事件监听器：订阅订单上下文的"订单已取消"事件，完成自动退款。
 *
 * DDD 要点：这是【补偿/逆向流程】的事件编排示范——
 * 取消订单是一个"流程发起方"，库存释放与退款是两个"订阅方"，
 * 各上下文独立响应同一事实，彼此解耦。
 */
@Component
@RequiredArgsConstructor
public class PaymentEventHandler {

    private final PaymentRepository paymentRepository;
    private final PaymentGateway paymentGateway;
    private final DomainEventPublisher domainEventPublisher;

    @EventListener
    @Transactional
    public void on(OrderCancelledEvent event) {
        paymentRepository.findByOrderIdAndStatus(event.getOrderId(), PaymentStatus.SUCCESS).ifPresent(payment -> {
            PaymentGatewayResponse response = paymentGateway.refund(new PaymentGatewayRequest(
                    payment.getId(), payment.getAmount(), payment.getChannel(), "订单取消退款"));
            if (!response.success()) {
                throw new DomainException("渠道退款失败：" + response.message());
            }
            payment.markRefunded(response.transactionNo());
            paymentRepository.save(payment);
            domainEventPublisher.publishAll(payment.pullDomainEvents());
        });
    }
}
