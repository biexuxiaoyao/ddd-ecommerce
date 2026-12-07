package com.example.dddecommerce.domain.inventory;

import java.util.List;
import java.util.Optional;

/** 库存仓储接口（实现位于基础设施层）。 */
public interface InventoryRepository {

    Optional<Inventory> findBySkuId(String skuId);

    Optional<Inventory> findBySkuIdForUpdate(String skuId);

    void save(Inventory inventory);

    /** 原子预占，重复订单项复用已有记录。 */
    void reserve(String orderId, SkuQuantity item);

    List<String> findSkuIdsByOrderId(String orderId);
}
