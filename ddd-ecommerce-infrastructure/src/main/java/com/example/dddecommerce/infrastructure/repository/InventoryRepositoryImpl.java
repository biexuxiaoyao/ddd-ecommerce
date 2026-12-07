package com.example.dddecommerce.infrastructure.repository;

import com.example.dddecommerce.domain.inventory.InsufficientStockException;
import com.example.dddecommerce.domain.inventory.Inventory;
import com.example.dddecommerce.domain.inventory.ReservationStatus;
import com.example.dddecommerce.domain.inventory.SkuQuantity;
import com.example.dddecommerce.domain.shared.ResourceNotFoundException;
import com.example.dddecommerce.domain.inventory.InventoryRepository;
import com.example.dddecommerce.infrastructure.persistence.converter.InventoryConverter;
import com.example.dddecommerce.infrastructure.persistence.jpa.InventoryJpaRepository;
import com.example.dddecommerce.infrastructure.persistence.jpa.InventoryReservationJpaRepository;
import com.example.dddecommerce.infrastructure.persistence.po.InventoryPO;
import com.example.dddecommerce.infrastructure.persistence.po.InventoryReservationPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** 库存仓储实现。 */
@Repository
@RequiredArgsConstructor
public class InventoryRepositoryImpl implements InventoryRepository {

    private final InventoryJpaRepository jpa;
    private final InventoryReservationJpaRepository reservations;

    @Override
    public Optional<Inventory> findBySkuId(String skuId) {
        return jpa.findById(skuId).map(InventoryConverter::toAggregate);
    }

    @Override
    public void save(Inventory inventory) {
        InventoryPO po = jpa.findById(inventory.getId()).orElse(null);
        if (po == null) {
            jpa.save(InventoryConverter.toPO(inventory));
        } else {
            InventoryConverter.copy(inventory, po);
            jpa.save(po);
        }
    }

    @Override
    public Optional<Inventory> findBySkuIdForUpdate(String skuId) {
        return jpa.findBySkuIdForUpdate(skuId).map(InventoryConverter::toAggregate);
    }

    @Override
    public void reserve(String orderId, SkuQuantity item) {
        String skuId = item.skuId();
        if (reservations.existsByOrderIdAndInventory_SkuId(orderId, skuId)) {
            return;
        }
        if (jpa.reserve(skuId, item.quantity()) == 0) {
            rejectUnlessAlreadyReserved(orderId, item);
            return;
        }

        // UPDATE 获取了库存行锁。若等待写锁期间另一事务完成了同一预占，撤销本次计数变更。
        if (reservations.existsByOrderIdAndInventory_SkuId(orderId, skuId)) {
            InventoryPO row = jpa.findBySkuIdForUpdate(skuId).orElseThrow();
            row.setAvailable(row.getAvailable() + item.quantity());
            row.setLocked(row.getLocked() - item.quantity());
            return;
        }
        InventoryReservationPO row = new InventoryReservationPO();
        row.setInventory(jpa.getReferenceById(skuId));
        row.setOrderId(orderId);
        row.setQuantity(item.quantity());
        row.setStatus(ReservationStatus.LOCKED);
        reservations.save(row);
    }

    private void rejectUnlessAlreadyReserved(String orderId, SkuQuantity item) {
        if (reservations.existsByOrderIdAndInventory_SkuId(orderId, item.skuId())) {
            return;
        }
        int available = jpa.findAvailable(item.skuId()).orElseThrow(
                () -> new ResourceNotFoundException("SKU[" + item.skuId() + "]不存在库存记录"));
        throw new InsufficientStockException("SKU[" + item.skuId() + "]库存不足：可用"
                + available + "，需要" + item.quantity());
    }

    @Override
    public List<String> findSkuIdsByOrderId(String orderId) {
        return reservations.findSkuIdsByOrderId(orderId);
    }
}
