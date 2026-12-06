package com.example.dddecommerce.domain.inventory;

import java.util.List;
import java.util.Optional;

/** 库存仓储接口（实现位于基础设施层）。 */
public interface InventoryRepository {

    Optional<Inventory> findBySkuId(String skuId);

    void save(Inventory inventory);

    /** 查找某订单占用过的所有库存聚合（取消订单时释放库存用）。 */
    List<Inventory> findByOrderId(String orderId);
}
