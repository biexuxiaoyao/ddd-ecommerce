package com.example.dddecommerce.infrastructure.persistence.jpa;

import com.example.dddecommerce.domain.order.OrderStatus;
import com.example.dddecommerce.infrastructure.persistence.po.OrderPO;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Spring Data JPA 仓储（基础设施层私有，领域层不可见）。 */
public interface OrderJpaRepository extends JpaRepository<OrderPO, String> {

    List<OrderPO> findByCustomerIdOrderByCreatedAtDesc(String customerId);

    long countByCustomerIdAndStatus(String customerId, OrderStatus status);
}
