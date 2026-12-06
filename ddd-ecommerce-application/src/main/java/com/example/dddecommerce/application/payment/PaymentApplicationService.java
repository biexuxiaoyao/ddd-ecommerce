package com.example.dddecommerce.application.payment;

import com.example.dddecommerce.application.payment.dto.PaymentDTO;
import com.example.dddecommerce.domain.order.InvalidOrderStateException;
import com.example.dddecommerce.domain.order.Order;
import com.example.dddecommerce.domain.order.OrderId;
import com.example.dddecommerce.domain.order.OrderRepository;
import com.example.dddecommerce.domain.order.OrderStatus;
import com.example.dddecommerce.domain.payment.Payment;
import com.example.dddecommerce.domain.payment.PaymentChannel;
import com.example.dddecommerce.domain.payment.PaymentFactory;
import com.example.dddecommerce.domain.payment.PaymentRepository;
import com.example.dddecommerce.domain.payment.gateway.PaymentGateway;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayRequest;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayResponse;
import com.example.dddecommerce.domain.shared.ResourceNotFoundException;
import com.example.dddecommerce.domain.shared.event.DomainEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 支付应用服务。
 *
 * DDD 要点：
 * 1. 支付上下文只读取订单的原始数据（金额/状态），不修改订单聚合；
 *    修改订单通过发布 PaymentSucceededEvent 由订单上下文自己完成（事件驱动）；
 * 2. 与真实支付渠道的交互全部收敛在 PaymentGateway 防腐层。
 */
@Service
@RequiredArgsConstructor
public class PaymentApplicationService {

    private final PaymentRepository paymentRepository;
    private final PaymentFactory paymentFactory;
    private final PaymentGateway paymentGateway;
    private final OrderRepository orderRepository;
    private final DomainEventPublisher domainEventPublisher;

    /** 用例：买家发起支付。 */
    @Transactional
    public PaymentDTO executePayment(PayOrderCommand command) {
        // 读取订单上下文数据（单体内部直连仓储读，微服务化时改为查询 API/事件快照）
        Order order = orderRepository.find(OrderId.of(command.orderId()))
                .orElseThrow(() -> new ResourceNotFoundException("订单不存在: " + command.orderId()));
        if (order.getStatus() != OrderStatus.CREATED) {
            throw new InvalidOrderStateException("仅待支付订单可以发起支付，当前状态: "
                    + order.getStatus().getDescription());
        }
        // 1. 工厂创建支付单
        Payment payment = paymentFactory.start(order.getId().value(),
                order.getTotalAmount(), PaymentChannel.of(command.channel()));
        // 2. 经防腐层调用外部支付渠道（外部报文不进入领域层）
        PaymentGatewayRequest request = new PaymentGatewayRequest(
                payment.getId(), payment.getAmount(), payment.getChannel(),
                "订单-" + order.getId().value());
        PaymentGatewayResponse response = paymentGateway.pay(request);
        // 3. 领域对象根据渠道结果变更状态并注册领域事件
        if (response.success()) {
            payment.markSuccess(response.transactionNo());
        } else {
            payment.markFailed(response.message());
        }
        // 4. 保存并发布事件（PaymentSucceededEvent → 订单上下文 markPaid → OrderPaidEvent → 库存扣减）
        paymentRepository.save(payment);
        domainEventPublisher.publishAll(payment.pullDomainEvents());
        return PaymentDTO.from(payment);
    }
}
