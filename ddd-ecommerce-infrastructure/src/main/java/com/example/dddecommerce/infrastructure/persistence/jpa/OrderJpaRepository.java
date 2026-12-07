package com.example.dddecommerce.infrastructure.persistence.jpa;

import com.example.dddecommerce.domain.order.OrderStatus;
import com.example.dddecommerce.infrastructure.persistence.po.OrderPO;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Spring Data JPA 仓储（基础设施层私有，领域层不可见）。 */
public interface OrderJpaRepository extends JpaRepository<OrderPO, String> {

    List<OrderPO> findByCustomerIdOrderByCreatedAtDesc(String customerId);

    @Query(value = "SELECT * FROM t_order WHERE order_id = :orderId FOR UPDATE", nativeQuery = true)
    Optional<OrderPO> findForUpdate(String orderId);

    @Query("""
            SELECT o.orderId FROM OrderPO o
            WHERE o.status = :status AND o.createdAt <= :cutoff
            ORDER BY o.createdAt, o.orderId
            """)
    List<String> findIdsCreatedBy(OrderStatus status, Instant cutoff, Pageable page);

    long countByCustomerIdAndStatusIn(String customerId, List<OrderStatus> statuses);
}
