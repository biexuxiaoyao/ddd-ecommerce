package com.example.dddecommerce.domain.inventory;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 库存聚合与库存领域服务单元测试（含幂等性与跨聚合原子预检）。 */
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
    void 领域服务保证跨SKU预检的原子性_全部成功或全部不锁() {
        FakeInventoryRepository repository = new FakeInventoryRepository();
        Inventory skuA = Inventory.create("S-A", 100);
        Inventory skuB = Inventory.create("S-B", 1);
        repository.save(skuA);
        repository.save(skuB);
        InventoryDomainService service = new InventoryDomainService(repository);

        assertThrows(InsufficientStockException.class, () -> service.lockForOrder("ORD-1",
                List.of(new SkuQuantity("S-A", 50), new SkuQuantity("S-B", 5))));

        Inventory afterA = repository.findBySkuId("S-A").orElseThrow();
        assertEquals(100, afterA.getAvailable());
        assertEquals(0, afterA.getLocked());
    }

    /** 测试专用内存仓储：证明领域层不依赖任何持久化框架。 */
    static class FakeInventoryRepository implements InventoryRepository {

        private final Map<String, Inventory> store = new HashMap<>();

        @Override
        public Optional<Inventory> findBySkuId(String skuId) {
            return Optional.ofNullable(store.get(skuId));
        }

        @Override
        public void save(Inventory inventory) {
            store.put(inventory.getId(), inventory);
        }

        @Override
        public List<Inventory> findByOrderId(String orderId) {
            return List.of();
        }
    }
}
