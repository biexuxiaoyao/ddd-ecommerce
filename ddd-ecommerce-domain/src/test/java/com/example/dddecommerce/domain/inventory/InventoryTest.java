package com.example.dddecommerce.domain.inventory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 库存聚合单元测试。 */
class InventoryTest {

    @Test
    void 锁定库存扣减可用量() {
        Inventory inventory = Inventory.create("S1", 100);
        inventory.lock("ORD-1", 30);
        assertEquals(70, inventory.getAvailable());
        assertEquals(30, inventory.getLocked());
        assertEquals(1, inventory.getReservations().size());
    }

    @Test
    void 库存不足时锁定失败() {
        Inventory inventory = Inventory.create("S1", 100);
        assertThrows(InsufficientStockException.class, () -> inventory.lock("ORD-1", 101));
    }

    @Test
    void 同一订单重复锁定是幂等的() {
        Inventory inventory = Inventory.create("S1", 100);
        inventory.lock("ORD-1", 30);
        inventory.lock("ORD-1", 30);
        assertEquals(70, inventory.getAvailable());
        assertEquals(30, inventory.getLocked());
    }

    @Test
    void 支付后锁定库存转为实际扣减() {
        Inventory inventory = Inventory.create("S1", 100);
        inventory.lock("ORD-1", 30);
        inventory.deduct("ORD-1");
        assertEquals(70, inventory.getAvailable());
        assertEquals(0, inventory.getLocked());
    }

    @Test
    void 未支付订单取消_释放锁定库存() {
        Inventory inventory = Inventory.create("S1", 100);
        inventory.lock("ORD-1", 30);
        inventory.release("ORD-1");
        assertEquals(100, inventory.getAvailable());
        assertEquals(0, inventory.getLocked());
    }

    @Test
    void 已扣减库存取消后回补_退款场景() {
        Inventory inventory = Inventory.create("S1", 100);
        inventory.lock("ORD-1", 30);
        inventory.deduct("ORD-1");
        inventory.release("ORD-1");
        assertEquals(100, inventory.getAvailable());
    }

    @Test
    void 已释放的预占收到重复创建时不重新锁定() {
        Inventory inventory = Inventory.create("S1", 100);
        inventory.lock("ORD-1", 30);
        inventory.release("ORD-1");
        inventory.lock("ORD-1", 30);
        assertEquals(100, inventory.getAvailable());
        assertEquals(0, inventory.getLocked());
        assertEquals(ReservationStatus.RELEASED, inventory.getReservations().get(0).getStatus());
    }
}
