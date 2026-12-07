package com.example.dddecommerce.infrastructure.persistence.jpa;

import com.example.dddecommerce.infrastructure.persistence.po.InventoryPO;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

/** 库存 JPA 仓储。 */
public interface InventoryJpaRepository extends JpaRepository<InventoryPO, String> {

    @Query(value = "SELECT * FROM t_inventory WHERE sku_id = :skuId FOR UPDATE", nativeQuery = true)
    Optional<InventoryPO> findBySkuIdForUpdate(String skuId);

    @Query("SELECT inventory.available FROM InventoryPO inventory WHERE inventory.skuId = :skuId")
    Optional<Integer> findAvailable(String skuId);

    @Modifying
    @Query("""
            UPDATE InventoryPO inventory
            SET inventory.available = inventory.available - :quantity,
                inventory.locked = inventory.locked + :quantity
            WHERE inventory.skuId = :skuId AND inventory.available >= :quantity
            """)
    int reserve(String skuId, int quantity);
}
