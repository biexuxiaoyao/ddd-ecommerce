package com.example.dddecommerce.application.payment;

import com.example.dddecommerce.domain.order.event.OrderCancelledEvent;
import com.example.dddecommerce.domain.payment.PaymentRepository;
import com.example.dddecommerce.domain.payment.PaymentStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class PaymentEventHandler {

    private final PaymentRepository payments;

    /** 和订单取消、库存释放一起提交退款意图。 */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void on(OrderCancelledEvent event) {
        payments.findByOrderIdAndStatus(event.getOrderId(), PaymentStatus.SUCCESS).ifPresent(payment -> {
            payment.requestRefund();
            payments.save(payment);
        });
    }
}
