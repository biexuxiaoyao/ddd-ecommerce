package com.example.dddecommerce.domain.inventory;

/**
 * 库存占用记录状态：
 * LOCKED 已锁定（下单未支付） → DEDUCTED 已扣减（支付成功）；
 * LOCKED / DEDUCTED → RELEASED 已释放（取消订单：未支付的还库存，已支付的回补库存）。
 */
public enum ReservationStatus {

    LOCKED("已锁定"),
    DEDUCTED("已扣减"),
    RELEASED("已释放");

    private final String description;

    ReservationStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
