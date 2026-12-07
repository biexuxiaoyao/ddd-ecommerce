package com.example.dddecommerce.infrastructure.persistence.jpa;

import com.example.dddecommerce.infrastructure.persistence.po.InventoryReservationPO;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface InventoryReservationJpaRepository extends JpaRepository<InventoryReservationPO, Long> {

    boolean existsByOrderIdAndInventory_SkuId(String orderId, String skuId);

    @Query("SELECT reservation.inventory.skuId FROM InventoryReservationPO reservation WHERE reservation.orderId = :orderId")
    List<String> findSkuIdsByOrderId(String orderId);
}
