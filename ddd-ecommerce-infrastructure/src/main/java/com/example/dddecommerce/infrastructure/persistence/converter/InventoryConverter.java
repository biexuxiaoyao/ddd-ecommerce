package com.example.dddecommerce.infrastructure.persistence.converter;

import com.example.dddecommerce.domain.inventory.Inventory;
import com.example.dddecommerce.domain.inventory.InventoryReservation;
import com.example.dddecommerce.infrastructure.persistence.po.InventoryPO;
import com.example.dddecommerce.infrastructure.persistence.po.InventoryReservationPO;

import java.util.ArrayList;

/** 库存聚合 ↔ 库存 PO 转换器（含占用记录子表同步）。 */
public final class InventoryConverter {

    private InventoryConverter() {
    }

    public static InventoryPO toPO(Inventory inventory) {
        InventoryPO po = new InventoryPO();
        po.setSkuId(inventory.getId());
        copyScalars(inventory, po);
        po.setReservations(new ArrayList<>(inventory.getReservations().stream()
                .map(r -> toReservationPO(r, po)).toList()));
        return po;
    }

    /** 库存数量与占用记录都会变化：全量同步（orphanRemoval 负责删除旧行）。 */
    public static void copy(Inventory source, InventoryPO target) {
        copyScalars(source, target);
        target.getReservations().clear();
        target.getReservations().addAll(source.getReservations().stream()
                .map(r -> toReservationPO(r, target)).toList());
    }

    public static Inventory toAggregate(InventoryPO po) {
        var reservations = po.getReservations().stream()
                .map(r -> InventoryReservation.reconstitute(r.getOrderId(), r.getQuantity(), r.getStatus()))
                .toList();
        return Inventory.reconstitute(po.getSkuId(), po.getAvailable(), po.getLocked(), reservations);
    }

    private static void copyScalars(Inventory inventory, InventoryPO po) {
        po.setAvailable(inventory.getAvailable());
        po.setLocked(inventory.getLocked());
    }

    private static InventoryReservationPO toReservationPO(InventoryReservation reservation, InventoryPO po) {
        InventoryReservationPO reservationPO = new InventoryReservationPO();
        reservationPO.setOrderId(reservation.getOrderId());
        reservationPO.setQuantity(reservation.getQuantity());
        reservationPO.setStatus(reservation.getStatus());
        reservationPO.setInventory(po);
        return reservationPO;
    }
}
