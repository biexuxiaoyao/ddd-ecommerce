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

    /**
     * 下单锁定库存：条件更新（只有够扣才扣）。
     *
     * {@code version = version + 1} 不是可选项：
     * 这是一条批量 UPDATE，绕过了实体，Hibernate 的乐观锁检查看不到它。
     * 如果不手动递增，其它事务里"先读出来、再存回去"的写法就检测不到这次变更，
     * 版本号也就失去了意义。
     */
    @Modifying
    @Query("""
            UPDATE InventoryPO inventory
            SET inventory.available = inventory.available - :quantity,
                inventory.locked = inventory.locked + :quantity,
                inventory.version = inventory.version + 1
            WHERE inventory.skuId = :skuId AND inventory.available >= :quantity
            """)
    int reserve(String skuId, int quantity);
}
