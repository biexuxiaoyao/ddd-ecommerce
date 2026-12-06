package com.example.dddecommerce.infrastructure.persistence.jpa;

import com.example.dddecommerce.infrastructure.persistence.po.InventoryPO;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 库存 JPA 仓储。 */
public interface InventoryJpaRepository extends JpaRepository<InventoryPO, String> {

    /** 按占用记录里的订单号反查库存聚合（跨子表关联查询）。 */
    List<InventoryPO> findByReservations_OrderId(String orderId);
}
