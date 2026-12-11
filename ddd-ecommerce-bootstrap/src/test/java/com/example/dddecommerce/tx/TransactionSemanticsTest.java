package com.example.dddecommerce.tx;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 事务语义回归测试——把 Spring 事务里最容易踩的四个坑钉成断言。
 *
 * 这些行为都不是"bug"，而是规范本身：
 *   1. 受检异常**默认不回滚**（只有 RuntimeException / Error 才回滚）
 *   2. @Transactional 自调用会**绕过代理**，注解完全失效
 *   3. 事务绑定在 ThreadLocal 上，**不会传播到新线程**
 *   4. 隔离级别决定"读到的能不能变"
 *
 * 它们共同的特点：代码看起来完全正常，出事时却查不出原因。
 * 用测试固定下来，比写在文档里可靠。
 *
 * 说明：本测试只用一张自建的 tx_lab 表，不碰任何业务表，
 * 因此不会干扰其它测试，也不需要清理业务数据。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:tx-semantics;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false",
        "app.ai.provider=mock",
        "app.demo.seed=false",
        "app.payment.recovery.enabled=false",
        "app.payment.callback.enabled=false"
})
class TransactionSemanticsTest {

    @Autowired
    private TxLab lab;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void prepareTable() {
        jdbc.execute("CREATE TABLE IF NOT EXISTS tx_lab (id VARCHAR(36) PRIMARY KEY, note VARCHAR(64))");
        jdbc.update("DELETE FROM tx_lab");
    }

    /**
     * 坑 1：受检异常默认不回滚。
     *
     * 很多人以为"抛异常就会回滚"。实际上 Spring 只对 RuntimeException 和 Error 回滚；
     * 抛 IOException 这类受检异常时，默认行为是 **提交**。
     * 典型事故：业务校验抛了自定义受检异常，脏数据被提交，事后对账才发现。
     */
    @Test
    void 受检异常默认不回滚() {
        assertThatThrownBy(() -> lab.insertThenThrowChecked("A"))
                .isInstanceOf(IOException.class);
        assertThat(count()).as("受检异常默认不回滚，写入了就留下了").isEqualTo(1);
    }

    /** 坑 1 的解法：显式声明 rollbackFor。 */
    @Test
    void rollbackFor声明后受检异常也会回滚() {
        assertThatThrownBy(() -> lab.insertThenThrowCheckedWithRollbackFor("B"))
                .isInstanceOf(IOException.class);
        assertThat(count()).as("声明 rollbackFor = Exception.class 后应回滚").isZero();
    }

    /** 对照组：运行时异常默认就回滚，不需要任何声明。 */
    @Test
    void 运行时异常默认回滚() {
        assertThatThrownBy(() -> lab.insertThenThrowRuntime("C"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(count()).isZero();
    }

    /**
     * 坑 2：自调用绕过代理，@Transactional 失效。
     *
     * Spring 的事务是**代理**实现的（AOP）。同类内部 `this.method()` 不经过代理，
     * 所以注解不生效——方法里的 SQL 直接以自动提交方式执行。
     * 这个坑之所以危险，是因为它"有时好有时坏"：
     * 从外部调用同一个方法时事务是有效的，自调用时无效。
     */
    @Test
    void 自调用会绕过代理导致事务失效() {
        assertThatThrownBy(() -> lab.callSelfAndThrow())
                .isInstanceOf(IOException.class);
        assertThat(count())
                .as("自调用的 rollbackFor 没有生效，说明代理被绕过")
                .isEqualTo(1);
    }

    /**
     * 坑 3：事务不跨线程。
     *
     * 事务状态存在 TransactionSynchronizationManager 的 ThreadLocal 里。
     * 在事务方法里 new Thread 去写库，新线程用的是**另一条连接**，
     * 它写下的数据已经独立提交，外层回滚也撤不回来。
     *
     * 典型事故：在主事务里开线程"顺手"记一条日志/发一条消息。
     */
    @Test
    void 新线程不继承事务_外层回滚撤不掉() throws Exception {
        assertThatThrownBy(() -> lab.insertInAnotherThreadThenFail())
                .isInstanceOf(IllegalStateException.class);
        // 外层自己写的被回滚了，但新线程写的留下了
        assertThat(count()).as("新线程写入独立提交，外层回滚无法撤销").isEqualTo(1);
    }

    /**
     * 坑 4-上：READ_COMMITTED 下会出现不可重复读。
     *
     * 同一个事务里读两次，中间别人提交了修改 —— 第二次会读到新值。
     * 这是 RC 的正常语义，不是 bug；问题在于业务代码默认以为"一个事务里读到的不会变"。
     */
    @Test
    void READ_COMMITTED下出现不可重复读() throws Exception {
        insertDirectly("I", "v1");

        List<String> seen = new ArrayList<>();
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);

        tx.executeWithoutResult(status -> {
            seen.add(readNote("I"));
            updateInAnotherThread("I", "v2");
            seen.add(readNote("I"));
        });

        assertThat(seen).as("RC 下第二次读到了别人已提交的新值").containsExactly("v1", "v2");
    }

    /**
     * 坑 4-下：REPEATABLE_READ 下同一事务内读到的值保持不变。
     *
     * 这正是"扣库存前先查余额、算完再更新"这类逻辑需要的保证：
     * 中途被别人的提交插队，就可能基于过期数据做决策。
     */
    @Test
    void REPEATABLE_READ下可重复读() throws Exception {
        insertDirectly("J", "v1");

        List<String> seen = new ArrayList<>();
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);

        tx.executeWithoutResult(status -> {
            seen.add(readNote("J"));
            updateInAnotherThread("J", "v2");
            seen.add(readNote("J"));
        });

        assertThat(seen).as("RR 下同一事务内两次读到的值必须相同").containsExactly("v1", "v1");
    }

    // ────────────────────────── 辅助方法 ──────────────────────────

    private int count() {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM tx_lab", Integer.class);
        return n == null ? 0 : n;
    }

    private String readNote(String id) {
        return jdbc.queryForObject("SELECT note FROM tx_lab WHERE id = ?", String.class, id);
    }

    private void insertDirectly(String id, String note) {
        jdbc.update("INSERT INTO tx_lab (id, note) VALUES (?, ?)", id, note);
    }

    /** 在独立线程里更新并等待完成，用来模拟"另一个事务已提交"。 */
    private void updateInAnotherThread(String id, String note) {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread worker = new Thread(() -> {
            try (var connection = jdbc.getDataSource().getConnection()) {
                connection.setAutoCommit(true);
                try (var statement = connection.prepareStatement("UPDATE tx_lab SET note = ? WHERE id = ?")) {
                    statement.setString(1, note);
                    statement.setString(2, id);
                    statement.executeUpdate();
                }
            } catch (Exception e) {
                failure.set(e);
            }
        }, "tx-update-worker");
        worker.start();
        try {
            worker.join(TimeUnit.SECONDS.toMillis(5));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        assertThat(failure.get()).as("独立线程更新失败").isNull();
    }

    // ────────────────────────── 被测的协作对象 ──────────────────────────

    @TestConfiguration
    static class Fixtures {
        @Bean
        TxLab txLab(JdbcTemplate jdbc) {
            return new TxLab(jdbc);
        }
    }

    /**
     * 事务语义演示用的 Bean。
     *
     * 必须是 Spring 管理的 Bean 才会被代理——直接 new 出来的对象上
     * @Transactional 一律无效，这本身就是"坑 2"的另一面。
     */
    static class TxLab {

        private final JdbcTemplate jdbc;

        TxLab(JdbcTemplate jdbc) {
            this.jdbc = jdbc;
        }

        @Transactional
        public void insertThenThrowChecked(String id) throws IOException {
            jdbc.update("INSERT INTO tx_lab (id, note) VALUES (?, ?)", id, "checked");
            throw new IOException("受检异常：默认不回滚");
        }

        @Transactional(rollbackFor = Exception.class)
        public void insertThenThrowCheckedWithRollbackFor(String id) throws IOException {
            jdbc.update("INSERT INTO tx_lab (id, note) VALUES (?, ?)", id, "checked-rollback");
            throw new IOException("受检异常：已声明 rollbackFor");
        }

        @Transactional
        public void insertThenThrowRuntime(String id) {
            jdbc.update("INSERT INTO tx_lab (id, note) VALUES (?, ?)", id, "runtime");
            throw new IllegalStateException("运行时异常：默认回滚");
        }

        /**
         * 自调用：this.xxx() 不经过代理，所以 insertThenThrowCheckedWithRollbackFor
         * 上的 @Transactional 完全不生效，连事务都不会开 —— 写入以自动提交方式落库。
         *
         * 注意外层**故意不加** @Transactional：
         * 否则内层的写入会落进外层事务，测试就分不清"是自调用失效"还是"外层事务边界"了。
         */
        public void callSelfAndThrow() throws IOException {
            this.insertThenThrowCheckedWithRollbackFor("D");
        }

        /**
         * 在主事务里开新线程写库。新线程拿不到事务上下文，
         * 用的是独立连接 + 自动提交。
         */
        @Transactional
        public void insertInAnotherThreadThenFail() throws Exception {
            jdbc.update("INSERT INTO tx_lab (id, note) VALUES (?, ?)", "E-outer", "outer");

            AtomicReference<Throwable> failure = new AtomicReference<>();
            Thread worker = new Thread(() -> {
                try {
                    jdbc.update("INSERT INTO tx_lab (id, note) VALUES (?, ?)", "E-inner", "inner");
                } catch (Throwable t) {
                    failure.set(t);
                }
            }, "tx-inner-writer");
            worker.start();
            worker.join(TimeUnit.SECONDS.toMillis(5));
            if (failure.get() != null) {
                throw new IllegalStateException("新线程写入失败", failure.get());
            }
            throw new IllegalStateException("外层失败：只回滚外层写入");
        }

        /** 用 REQUIRES_NEW 才需要的场景示意（当前测试未直接调用，保留以说明语义） */
        @Transactional(propagation = Propagation.REQUIRES_NEW)
        public void insertIndependently(String id, String note) {
            jdbc.update("INSERT INTO tx_lab (id, note) VALUES (?, ?)", id, note);
        }
    }
}
