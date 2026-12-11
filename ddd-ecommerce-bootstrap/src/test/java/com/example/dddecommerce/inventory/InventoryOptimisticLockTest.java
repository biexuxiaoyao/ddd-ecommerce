package com.example.dddecommerce.inventory;

import com.example.dddecommerce.domain.inventory.Inventory;
import com.example.dddecommerce.domain.inventory.InventoryRepository;
import com.example.dddecommerce.domain.inventory.SkuQuantity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * 库存乐观锁（{@code @Version}）语义测试。
 *
 * 这个测试要回答两个问题：
 *   1. 加上 @Version 之后，"先读出来、隔一会儿再存回去"的丢失更新能被发现吗？
 *   2. 批量 UPDATE（{@code reserve}）绕过了实体，Hibernate 会替它递增版本号吗？
 *
 * 答案分别是"能"和"**不会**"——所以那条批量 SQL 里必须手动写
 * {@code version = version + 1}。少了这一句，乐观锁在有批量更新的场景下形同虚设，
 * 而且它不会报错，只会静默地放过丢失更新。这正是最危险的地方。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:inventory-lock;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false",
        "app.ai.provider=mock",
        "app.demo.seed=true",
        "app.payment.recovery.enabled=false",
        "app.payment.callback.enabled=false"
})
class InventoryOptimisticLockTest {

    @Autowired
    private InventoryRepository inventory;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.update("DELETE FROM t_inventory_reservation");
        jdbc.update("DELETE FROM t_order_item");
        jdbc.update("DELETE FROM t_order");
        jdbc.update("UPDATE t_inventory SET available = 50, locked = 0, version = 0 WHERE sku_id IN ('S1', 'S2')");
    }

    /**
     * 场景：事务 A 读出货存聚合（version = 0）并持有它；
     *       事务 B 抢先执行了一次下单锁定（批量 UPDATE，version 变成 1）；
     *       事务 A 基于旧数据算完，把聚合存回去。
     *
     * 期望：A 的保存被版本检查拦下，抛乐观锁冲突——而不是默默覆盖掉 B 的变更。
     */
    @Test
    void 批量更新已递增版本_旧聚合保存会冲突() {
        TransactionTemplate outer = new TransactionTemplate(transactionManager);

        Throwable failure = catchThrowable(() -> outer.executeWithoutResult(status -> {
            Inventory stale = inventory.findBySkuId("S1").orElseThrow();
            assertThat(stale.getAvailable()).isEqualTo(50);

            // 另一个事务抢先锁定 1 件：available 48→49? 不，是从 50 扣到 49，并且 version 0→1
            reserveInAnotherTransaction("ORD-BUMP", 1);

            // 基于"还是 50 件可用"的旧认知继续操作
            stale.lock("ORD-STALE", 1);
            inventory.save(stale);
        }));

        assertThat(isOptimisticLockFailure(failure))
                .as("应抛乐观锁冲突，实际抛出：%s", failure)
                .isTrue();

        // 冲突后数据应保持 B 的结果：49 可用、1 锁定
        assertThat(readInt("available")).isEqualTo(49);
        assertThat(readInt("locked")).isEqualTo(1);
    }

    /** 对照组：没有并发修改时，同样的读-改-写能正常提交。 */
    @Test
    void 无并发时保存成功() {
        TransactionTemplate outer = new TransactionTemplate(transactionManager);
        outer.executeWithoutResult(status -> {
            Inventory current = inventory.findBySkuId("S1").orElseThrow();
            current.lock("ORD-OK", 1);
            inventory.save(current);
        });

        assertThat(readInt("available")).isEqualTo(49);
        assertThat(readInt("locked")).isEqualTo(1);
        assertThat(readInt("version"))
                .as("实体保存也会让版本号递增")
                .isEqualTo(1);
    }

    /** 批量 UPDATE 本身必须把版本号推进，否则后续的乐观锁检查看不到它。 */
    @Test
    void 批量更新会把版本号推进() {
        assertThat(readInt("version")).isZero();

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> inventory.reserve("ORD-V1", new SkuQuantity("S1", 1)));
        assertThat(readInt("version")).isEqualTo(1);

        tx.executeWithoutResult(status -> inventory.reserve("ORD-V2", new SkuQuantity("S1", 1)));
        assertThat(readInt("version")).as("每次批量更新都要 +1").isEqualTo(2);
    }

    // ────────────────────────── 辅助 ──────────────────────────

    /** 在独立线程、独立事务里走真实的下单锁定路径（含手动版本号递增）。 */
    private void reserveInAnotherTransaction(String orderId, int quantity) {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread worker = new Thread(() -> {
            try {
                new TransactionTemplate(transactionManager)
                        .executeWithoutResult(status ->
                                inventory.reserve(orderId, new SkuQuantity("S1", quantity)));
            } catch (Throwable t) {
                failure.set(t);
            }
        }, "reserve-worker");
        worker.start();
        try {
            worker.join(TimeUnit.SECONDS.toMillis(10));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        assertThat(failure.get()).as("独立事务里的锁定失败").isNull();
    }

    private int readInt(String column) {
        Integer value = jdbc.queryForObject(
                "SELECT " + column + " FROM t_inventory WHERE sku_id = 'S1'", Integer.class);
        return value == null ? 0 : value;
    }

    /** 沿 cause 链判断是不是乐观锁冲突（Hibernate 原生异常与 Spring 翻译后的异常都算）。 */
    private static boolean isOptimisticLockFailure(Throwable failure) {
        for (Throwable current = failure; current != null; current = current.getCause()) {
            String type = current.getClass().getName();
            if (type.contains("OptimisticLock") || type.contains("StaleObjectState")
                    || type.contains("StaleState")) {
                return true;
            }
            if (current.getCause() == current) {
                break;
            }
        }
        return false;
    }
}
