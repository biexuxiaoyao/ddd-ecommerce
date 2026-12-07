package com.example.dddecommerce.domain.inventory;

import com.example.dddecommerce.domain.shared.ResourceNotFoundException;

import java.util.Comparator;
import java.util.List;

/** 按固定 SKU 顺序更新库存，由调用方的事务提供跨 SKU 原子性。 */
public class InventoryDomainService {

    private final InventoryRepository inventoryRepository;

    public InventoryDomainService(InventoryRepository inventoryRepository) {
        this.inventoryRepository = inventoryRepository;
    }

    public void lockForOrder(String orderId, List<SkuQuantity> items) {
        for (SkuQuantity item : sorted(items)) {
            inventoryRepository.reserve(orderId, item);
        }
    }

    public void deductForOrder(String orderId, List<SkuQuantity> items) {
        for (SkuQuantity item : sorted(items)) {
            Inventory inventory = loadForUpdate(item.skuId());
            inventory.deduct(orderId);
            inventoryRepository.save(inventory);
        }
    }

    public void releaseForOrder(String orderId) {
        for (String skuId : inventoryRepository.findSkuIdsByOrderId(orderId).stream().sorted().toList()) {
            Inventory inventory = loadForUpdate(skuId);
            inventory.release(orderId);
            inventoryRepository.save(inventory);
        }
    }

    private List<SkuQuantity> sorted(List<SkuQuantity> items) {
        return items.stream().sorted(Comparator.comparing(SkuQuantity::skuId)).toList();
    }

    private Inventory loadForUpdate(String skuId) {
        return inventoryRepository.findBySkuIdForUpdate(skuId)
                .orElseThrow(() -> new ResourceNotFoundException("SKU[" + skuId + "]不存在库存记录"));
    }
}
