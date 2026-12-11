package com.example.dddecommerce.query;

import com.example.dddecommerce.application.order.OrderApplicationService;
import com.example.dddecommerce.application.order.OrderItemCommand;
import com.example.dddecommerce.application.order.OrderQueryService;
import com.example.dddecommerce.application.order.PlaceOrderCommand;
import com.example.dddecommerce.domain.catalog.ProductRepository;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import jakarta.persistence.EntityManagerFactory;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 查询 SQL 条数回归测试——把"一次查询该发几条 SQL"钉成断言。
 *
 * 覆盖两条不同的读路径，观察手段也不同：
 *
 * 1. **聚合路径**（商品列表）：{@code @OneToMany} 是 EAGER，没有 {@code @EntityGraph}
 *    时会退化成 N+1。用 Hibernate 的 StatementCount 统计断言为 1。
 *
 * 2. **投影路径**（订单列表）：走 {@code JdbcOrderSummaries} 的原生 SQL，不加载聚合。
 *    Hibernate 统计看不到原生 JDBC，所以断言为 0 —— 0 恰好证明"完全没经过 JPA"。
 *
 * 这类问题在开发环境（几十条数据）完全看不出来，数据量一上来就把数据库打满。
 * 光靠 code review 挡不住，所以必须用断言守。
 *
 * 加列/加关联导致这些断言变红时，先确认是预期变更，再更新数字——
 * 别直接把断言删了。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:query-count;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false",
        // 打开统计是这套断言的前提；生产环境不要开（有额外开销）
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "app.ai.provider=mock",
        "app.demo.seed=true",
        "app.payment.recovery.enabled=false",
        "app.payment.callback.enabled=false"
})
class QueryStatementCountTest {

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private ProductRepository products;

    @Autowired
    private OrderApplicationService orders;

    @Autowired
    private OrderQueryService orderQueries;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.update("DELETE FROM t_payment_review");
        jdbc.update("DELETE FROM t_inventory_reservation");
        jdbc.update("DELETE FROM t_order_item");
        jdbc.update("DELETE FROM t_order");
        jdbc.update("DELETE FROM t_payment");
        jdbc.update("DELETE FROM t_checkout_receipt");
        jdbc.update("DELETE FROM t_checkout_buyer");
        jdbc.update("UPDATE t_inventory SET available = 50, locked = 0 WHERE sku_id IN ('S1', 'S2')");
    }

    /**
     * 商品列表：3 个商品 × 每个 2 个 SKU。
     *
     * 修复前（EAGER 集合，无 EntityGraph）：1 + 3 = 4 条 SQL。
     * 修复后（@EntityGraph 走 left join）：1 条。
     */
    @Test
    void 商品列表只应产生一条SQL() {
        Statistics stats = statistics();
        stats.clear();

        var onSale = products.findOnSale();

        assertThat(onSale).isNotEmpty();
        assertThat(stats.getPrepareStatementCount())
                .as("商品列表的 SQL 条数（N+1 回归）。当前=%d", stats.getPrepareStatementCount())
                .isEqualTo(1);
    }

    /**
     * 订单列表：3 个订单 × 每个 1 个订单项。
     *
     * 这条路径现在走**读侧投影**（{@code JdbcOrderSummaries}），用一条原生 SQL 直接产出 DTO，
     * 完全不加载聚合。因此这里断言的是 **Hibernate 语句数为 0**。
     *
     * 为什么是 0 而不是 1：
     * {@code Statistics.getPrepareStatementCount()} 只统计 **Hibernate 发出**的 SQL，
     * 原生 JDBC（JdbcClient / JdbcTemplate）不计入。所以 0 恰好说明
     * "订单列表根本没经过 JPA，也没有加载 Order 聚合" —— 这正是本次改造的目的。
     *
     * 如果有人把实现改回 {@code orderRepository.findByCustomer(...)} 的老路，
     * 这个数字会立刻变成 4（1 条查主表 + 3 条 follow-on），测试随即变红。
     *
     * 同时仍然断言 DTO 内容的正确性：优化不能把 itemCount、金额格式改坏。
     */
    @Test
    void 订单列表走投影_不经过Hibernate() {
        placeOrder();
        placeOrder();
        placeOrder();

        Statistics stats = statistics();
        stats.clear();

        var summaries = orderQueries.listCustomerOrders("buyer-a");

        assertThat(summaries).hasSize(3);
        assertThat(summaries).allSatisfy(summary -> {
            assertThat(summary.orderId()).isNotBlank();
            assertThat(summary.itemCount()).isEqualTo(1);
            assertThat(summary.totalAmount()).isEqualTo("¥5999.00");
        });
        assertThat(stats.getPrepareStatementCount())
                .as("Hibernate 语句数（投影路径应为 0；若回退到聚合路径会变成 4）。当前=%d",
                        stats.getPrepareStatementCount())
                .isZero();
    }

    private void placeOrder() {
        orders.placeOrder(new PlaceOrderCommand("buyer-a", "浙江省", "杭州市", "西湖区", "文三路 100 号",
                List.of(new OrderItemCommand("P1", "S1", 1))));
    }

    private Statistics statistics() {
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        assertThat(stats.isStatisticsEnabled())
                .as("需要在测试属性里开启 hibernate.generate_statistics")
                .isTrue();
        return stats;
    }
}
