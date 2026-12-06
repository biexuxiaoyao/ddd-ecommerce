package com.example.dddecommerce.infrastructure.persistence.jpa;

import com.example.dddecommerce.infrastructure.persistence.po.PaymentPO;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** 支付单 JPA 仓储。 */
public interface PaymentJpaRepository extends JpaRepository<PaymentPO, String> {

    Optional<PaymentPO> findByOrderId(String orderId);
}
