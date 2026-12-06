package com.example.dddecommerce.domain.inventory;

import com.example.dddecommerce.domain.shared.AggregateRoot;
import com.example.dddecommerce.domain.shared.DomainException;
import lombok.Getter;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 库存聚合根（独立支撑域上下文）。
 *
 * DDD 要点：
 * 1. 库存是独立上下文/聚合：生命周期、关注点与"商品目录"完全不同
 *    （目录关心展示，库存关心占用的强一致）；
 * 2. 采用【两阶段模型】：下单锁定(LOCKED) → 支付扣减(DEDUCTED) / 取消释放(RELEASED)；
 * 3. 所有变更都有占用记录兜底，天然幂等。
 */
@Getter
public class Inventory extends AggregateRoot<String> {

    /** SKU ID 作为聚合标识（跨上下文仅引用原始 ID，不复用商品上下文的 SkuId 类型） */
    private final String skuId;
    /** 可售库存 */
    private int available;
    /** 锁定库存（已被未支付订单占用） */
    private int locked;
    private final List<InventoryReservation> reservations = new ArrayList<>();

    Inventory(String skuId, int available) {
        if (skuId == null || skuId.isBlank()) {
            throw new DomainException("SKU ID不能为空");
        }
        if (available < 0) {
            throw new DomainException("库存数量不能为负数");
        }
        this.skuId = skuId;
        this.available = available;
        this.locked = 0;
    }

    public static Inventory create(String skuId, int available) {
        return new Inventory(skuId, available);
    }

    /** 仅供基础设施层重建聚合使用。 */
    public static Inventory reconstitute(String skuId, int available, int locked,
                                         List<InventoryReservation> reservations) {
        Inventory inventory = new Inventory(skuId, available);
        inventory.locked = locked;
        inventory.reservations.addAll(reservations);
        return inventory;
    }

    /** 预检：可售库存是否足够（供领域服务做跨 SKU 的 all-or-nothing 预检）。 */
    public boolean canLock(int quantity) {
        return available >= quantity;
    }

    /** 锁定库存（下单）。幂等：同一订单重复锁定直接返回。 */
    public void lock(String orderId, int quantity) {
        if (quantity <= 0) {
            throw new DomainException("锁定数量必须为正数");
        }
        if (hasActiveReservation(orderId)) {
            return;
        }
        if (available < quantity) {
            throw new InsufficientStockException(
                    "SKU[" + skuId + "]库存不足：可用" + available + "，需要" + quantity);
        }
        this.available -= quantity;
        this.locked += quantity;
        this.reservations.add(InventoryReservation.locked(orderId, quantity));
    }

    /** 扣减库存（支付成功，锁定转为实际扣减）。幂等：已扣减则直接返回。 */
    public void deduct(String orderId) {
        Optional<InventoryReservation> active = activeReservationOf(orderId);
        if (active.isEmpty()) {
            throw new DomainException("订单[" + orderId + "]在SKU[" + skuId + "]上没有有效占用记录，无法扣减");
        }
        InventoryReservation reservation = active.get();
        if (reservation.getStatus() == ReservationStatus.DEDUCTED) {
            return;
        }
        reservation.markDeducted();
        this.locked -= reservation.getQuantity();
    }

    /** 释放库存（取消订单）：未支付的还库存；已扣减的（退款场景）回补库存。幂等。 */
    public void release(String orderId) {
        reservationOf(orderId).ifPresent(reservation -> {
            if (reservation.getStatus() == ReservationStatus.RELEASED) {
                return;
            }
            if (reservation.getStatus() == ReservationStatus.LOCKED) {
                this.locked -= reservation.getQuantity();
                this.available += reservation.getQuantity();
            } else {
                this.available += reservation.getQuantity();
            }
            reservation.markReleased();
        });
    }

    private boolean hasActiveReservation(String orderId) {
        return reservations.stream()
                .anyMatch(r -> r.getOrderId().equals(orderId) && r.getStatus() != ReservationStatus.RELEASED);
    }

    private Optional<InventoryReservation> activeReservationOf(String orderId) {
        return reservations.stream()
                .filter(r -> r.getOrderId().equals(orderId) && r.getStatus() != ReservationStatus.RELEASED)
                .findFirst();
    }

    private Optional<InventoryReservation> reservationOf(String orderId) {
        return reservations.stream().filter(r -> r.getOrderId().equals(orderId)).findFirst();
    }

    @Override
    public String getId() {
        return skuId;
    }
}
