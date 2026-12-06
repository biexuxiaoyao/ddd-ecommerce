package com.example.dddecommerce.infrastructure.repository;

import com.example.dddecommerce.domain.inventory.Inventory;
import com.example.dddecommerce.domain.inventory.InventoryRepository;
import com.example.dddecommerce.infrastructure.persistence.converter.InventoryConverter;
import com.example.dddecommerce.infrastructure.persistence.jpa.InventoryJpaRepository;
import com.example.dddecommerce.infrastructure.persistence.po.InventoryPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** 库存仓储实现。 */
@Repository
@RequiredArgsConstructor
public class InventoryRepositoryImpl implements InventoryRepository {

    private final InventoryJpaRepository jpa;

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
    public List<Inventory> findByOrderId(String orderId) {
        return jpa.findByReservations_OrderId(orderId).stream()
                .map(InventoryConverter::toAggregate).toList();
    }
}
