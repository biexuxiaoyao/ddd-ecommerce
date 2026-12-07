package com.example.dddecommerce.application.payment;

import com.example.dddecommerce.application.order.OrderPaymentWindow;
import com.example.dddecommerce.domain.order.InvalidOrderStateException;
import com.example.dddecommerce.domain.order.Order;
import com.example.dddecommerce.domain.order.OrderId;
import com.example.dddecommerce.domain.order.OrderRepository;
import com.example.dddecommerce.domain.order.OrderStatus;
import com.example.dddecommerce.domain.payment.Payment;
import com.example.dddecommerce.domain.payment.PaymentChannel;
import com.example.dddecommerce.domain.payment.PaymentFactory;
import com.example.dddecommerce.domain.payment.PaymentRepository;
import com.example.dddecommerce.domain.payment.PaymentStatus;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayResponse;
import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.ResourceNotFoundException;
import com.example.dddecommerce.domain.shared.event.DomainEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

@Service
@RequiredArgsConstructor
class PaymentTransactions {

    private static final Duration DISPATCH_LEASE = Duration.ofSeconds(30);
    private static final int RECOVERY_BATCH_SIZE = 50;

    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final PaymentFactory factory;
    private final DomainEventPublisher events;
    private final Clock clock;
    private final OrderPaymentWindow paymentWindow;

    record Preparation(Payment payment, boolean shouldCallChannel) {
    }

    record Completion(Payment payment, boolean changed) {
    }

    /** 在短事务中取得支付资格并保存支付号。 */
    @Transactional
    public Preparation prepare(PayOrderCommand command) {
        Order order = lockOrder(command.orderId());
        PaymentChannel channel = PaymentChannel.of(command.channel());

        if (order.getStatus() == OrderStatus.CREATED) {
            if (paymentWindow.isExpired(order)) {
                throw new InvalidOrderStateException("订单已超过支付期限");
            }
            order.beginPayment();
            Payment payment = factory.start(order.getId().value(), order.getTotalAmount(), channel);
            payment.claimDispatch(clock.instant(), DISPATCH_LEASE);
            payments.save(payment);
            orders.save(order);
            return new Preparation(payment, true);
        }

        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new InvalidOrderStateException("订单已取消，不能发起支付");
        }
        PaymentStatus expected = order.getStatus() == OrderStatus.PAYMENT_PENDING
                ? PaymentStatus.CREATED : PaymentStatus.SUCCESS;
        Payment existing = payments.findByOrderIdAndStatus(command.orderId(), expected)
                .orElseThrow(() -> new InvalidOrderStateException("当前订单不能发起支付：" + order.getStatus().getDescription()));
        if (existing.getChannel() != channel) {
            throw new DomainException("订单已有支付单，支付渠道不匹配");
        }
        return new Preparation(existing, false);
    }

    @Transactional(readOnly = true)
    public List<Payment> duePayments() {
        return payments.findDispatchDue(PaymentStatus.CREATED, clock.instant(), RECOVERY_BATCH_SIZE);
    }

    /** 同一订单行串行化重试派发；支付号在首次准备事务中分配。 */
    @Transactional
    public Preparation claimDispatch(Payment attempt) {
        Order order = lockOrder(attempt.getOrderId());
        Payment payment = find(attempt.getId());
        boolean claimed = order.getStatus() == OrderStatus.PAYMENT_PENDING
                && payment.getStatus() == PaymentStatus.CREATED
                && payment.claimDispatch(clock.instant(), DISPATCH_LEASE);
        if (claimed) {
            payments.save(payment);
        }
        return new Preparation(payment, claimed);
    }

    @Transactional(readOnly = true)
    public List<Payment> dueRefunds() {
        return payments.findDispatchDue(PaymentStatus.REFUND_PENDING, clock.instant(), RECOVERY_BATCH_SIZE);
    }

    @Transactional
    public boolean claimRefund(Payment attempt) {
        Order order = lockOrder(attempt.getOrderId());
        Payment payment = find(attempt.getId());
        if (order.getStatus() != OrderStatus.CANCELLED || payment.getStatus() != PaymentStatus.REFUND_PENDING
                || !payment.claimDispatch(clock.instant(), DISPATCH_LEASE)) {
            return false;
        }
        payments.save(payment);
        return true;
    }

    @Transactional
    public boolean completeRefund(Payment attempt, String transactionNo) {
        lockOrder(attempt.getOrderId());
        Payment payment = find(attempt.getId());
        if (payment.getStatus() != PaymentStatus.REFUND_PENDING) {
            return false;
        }
        payment.markRefunded(transactionNo);
        payments.save(payment);
        events.publishAll(payment.pullDomainEvents());
        return true;
    }

    private Payment find(String paymentNo) {
        return payments.find(paymentNo)
                .orElseThrow(() -> new ResourceNotFoundException("支付单不存在：" + paymentNo));
    }

    /** 串行确认渠道结果，支付成功事件与本地订单及库存变更一起提交。 */
    @Transactional
    public Completion complete(Payment attempt, PaymentGatewayResponse response) {
        Order order = lockOrder(attempt.getOrderId());
        Payment payment = find(attempt.getId());
        if (payment.getStatus() != PaymentStatus.CREATED) {
            return new Completion(payment, false);
        }
        if (order.getStatus() != OrderStatus.PAYMENT_PENDING) {
            throw new InvalidOrderStateException("订单未处于支付处理中：" + order.getId().value());
        }

        if (response.success()) {
            payment.markSuccess(response.transactionNo());
        } else {
            payment.markFailed(response.message());
            order.paymentFailed();
            orders.save(order);
        }
        payments.save(payment);
        events.publishAll(payment.pullDomainEvents());
        return new Completion(payment, true);
    }

    private Order lockOrder(String orderId) {
        return orders.findForUpdate(OrderId.of(orderId))
                .orElseThrow(() -> new ResourceNotFoundException("订单不存在：" + orderId));
    }
}
