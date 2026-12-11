package com.example.dddecommerce.infrastructure.persistence.jpa;

import com.example.dddecommerce.domain.payment.PaymentStatus;
import com.example.dddecommerce.infrastructure.persistence.po.PaymentPO;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** 支付单 JPA 仓储。 */
public interface PaymentJpaRepository extends JpaRepository<PaymentPO, String> {

    @Query("""
            SELECT payment FROM PaymentPO payment
            WHERE payment.status = :status
              AND (payment.dispatchAfter IS NULL OR payment.dispatchAfter <= :now)
            ORDER BY payment.dispatchAfter ASC NULLS FIRST, payment.paymentNo ASC
            """)
    List<PaymentPO> findDispatchDue(PaymentStatus status, Instant now, Pageable page);

    Optional<PaymentPO> findByOrderIdAndStatus(String orderId, PaymentStatus status);

    Optional<PaymentPO> findByOrderIdAndStatusIn(String orderId, List<PaymentStatus> statuses);
}
