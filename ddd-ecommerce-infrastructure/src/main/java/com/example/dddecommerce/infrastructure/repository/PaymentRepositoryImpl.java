package com.example.dddecommerce.infrastructure.repository;

import com.example.dddecommerce.domain.payment.Payment;
import com.example.dddecommerce.domain.payment.PaymentRepository;
import com.example.dddecommerce.domain.payment.PaymentStatus;
import com.example.dddecommerce.infrastructure.persistence.converter.PaymentConverter;
import com.example.dddecommerce.infrastructure.persistence.jpa.PaymentJpaRepository;
import com.example.dddecommerce.infrastructure.persistence.po.PaymentPO;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** 支付单仓储实现。 */
@Repository
@RequiredArgsConstructor
public class PaymentRepositoryImpl implements PaymentRepository {

    private final PaymentJpaRepository jpa;

    @Override
    public void save(Payment payment) {
        PaymentPO po = jpa.findById(payment.getId()).orElse(null);
        if (po == null) {
            jpa.save(PaymentConverter.toPO(payment));
        } else {
            PaymentConverter.copy(payment, po);
            jpa.save(po);
        }
    }

    @Override
    public Optional<Payment> find(String paymentNo) {
        return jpa.findById(paymentNo).map(PaymentConverter::toAggregate);
    }

    @Override
    public List<Payment> findDispatchDue(PaymentStatus status, Instant now, int limit) {
        return jpa.findDispatchDue(status, now, PageRequest.of(0, limit)).stream()
                .map(PaymentConverter::toAggregate).toList();
    }

    @Override
    public Optional<Payment> findByOrderIdAndStatus(String orderId, PaymentStatus status) {
        return jpa.findByOrderIdAndStatus(orderId, status).map(PaymentConverter::toAggregate);
    }

    @Override
    public Optional<Payment> findRefundByOrderId(String orderId) {
        return jpa.findByOrderIdAndStatusIn(orderId, List.of(PaymentStatus.REFUND_PENDING, PaymentStatus.REFUNDED))
                .map(PaymentConverter::toAggregate);
    }
}
