package com.example.dddecommerce.domain.inventory;

import com.example.dddecommerce.domain.shared.Entity;
import lombok.Getter;

/**
 * 库存占用记录——库存聚合内的实体（局部标识=订单号）。
 *
 * DDD 要点：
 * 1. 通过记录"哪个订单占用了多少库存"实现【幂等】：
 *    重复锁定/重复释放不会导致数据错乱；
 * 2. 状态机：LOCKED → DEDUCTED → (RELEASED) / LOCKED → RELEASED。
 */
@Getter
public class InventoryReservation extends Entity<String> {

    private final String orderId;
    private final int quantity;
    private ReservationStatus status;

    InventoryReservation(String orderId, int quantity, ReservationStatus status) {
        this.orderId = orderId;
        this.quantity = quantity;
        this.status = status;
    }

    static InventoryReservation locked(String orderId, int quantity) {
        return new InventoryReservation(orderId, quantity, ReservationStatus.LOCKED);
    }

    /** 仅供基础设施层重建聚合使用。 */
    public static InventoryReservation reconstitute(String orderId, int quantity, ReservationStatus status) {
        return new InventoryReservation(orderId, quantity, status);
    }

    void markDeducted() {
        this.status = ReservationStatus.DEDUCTED;
    }

    void markReleased() {
        this.status = ReservationStatus.RELEASED;
    }

    @Override
    public String getId() {
        return orderId;
    }
}
