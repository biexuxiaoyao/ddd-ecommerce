package com.example.dddecommerce.domain.inventory;

import com.example.dddecommerce.domain.shared.ResourceNotFoundException;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 库存领域服务（Domain Service 的典型示范）。
 *
 * 为什么需要领域服务？
 * 一次下单要锁定【多个】库存聚合（每个 SKU 一个聚合），
 * 规则"要么全部锁定成功，要么全部不锁"（all-or-nothing）跨越多个聚合，
 * 不属于任何单个聚合 —— 这正是领域服务的用武之地。
 *
 * 实现手段：先对所有聚合做【预检】，再统一执行变更，最后统一保存。
 */
public class InventoryDomainService {

    private final InventoryRepository inventoryRepository;

    public InventoryDomainService(InventoryRepository inventoryRepository) {
        this.inventoryRepository = inventoryRepository;
    }

    /** 下单锁定库存（跨聚合一致性：先预检后变更）。 */
    public void lockForOrder(String orderId, List<SkuQuantity> items) {
        // 第一遍：预检（不修改任何状态）
        for (SkuQuantity item : items) {
            Inventory inventory = loadInventory(item.skuId());
            if (!inventory.canLock(item.quantity())) {
                throw new InsufficientStockException(
                        "SKU[" + item.skuId() + "]库存不足：可用" + inventory.getAvailable()
                                + "，需要" + item.quantity());
            }
        }
        // 第二遍：统一变更
        for (SkuQuantity item : items) {
            Inventory inventory = loadInventory(item.skuId());
            inventory.lock(orderId, item.quantity());
            inventoryRepository.save(inventory);
        }
    }

    /** 支付成功：锁定库存转为实际扣减。 */
    public void deductForOrder(String orderId, List<SkuQuantity> items) {
        for (SkuQuantity item : items) {
            Inventory inventory = loadInventory(item.skuId());
            inventory.deduct(orderId);
            inventoryRepository.save(inventory);
        }
    }

    /** 取消订单：释放该订单占用的全部库存（幂等）。 */
    public void releaseForOrder(String orderId) {
        inventoryRepository.findByOrderId(orderId)
                .forEach(inventory -> {
                    inventory.release(orderId);
                    inventoryRepository.save(inventory);
                });
    }

    private Inventory loadInventory(String skuId) {
        return inventoryRepository.findBySkuId(skuId)
                .orElseThrow(() -> new ResourceNotFoundException("SKU[" + skuId + "]不存在库存记录"));
    }
}
