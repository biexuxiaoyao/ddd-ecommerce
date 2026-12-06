package com.example.dddecommerce.domain.order;

import com.example.dddecommerce.domain.shared.Specification;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * 订单取消规约（Specification 模式的落地示例）。
 *
 * 业务规则：
 * 1. 待支付订单：随时可取消；
 * 2. 已支付订单：支付后 24 小时内且未发货可取消；
 * 3. 其他状态不可取消。
 *
 * 注入 Clock 而不是直接调用 Instant.now()，是为了可测试（测试可传入固定时钟）。
 */
public class OrderCancellationPolicy implements Specification<Order> {

    private static final Duration PAID_CANCEL_WINDOW = Duration.ofHours(24);

    private final Clock clock;

    public OrderCancellationPolicy(Clock clock) {
        this.clock = clock;
    }

    @Override
    public boolean isSatisfiedBy(Order order) {
        if (order.getStatus() == OrderStatus.CREATED) {
            return true;
        }
        if (order.getStatus() == OrderStatus.PAID && order.getPaidAt() != null) {
            Instant deadline = order.getPaidAt().plus(PAID_CANCEL_WINDOW);
            return !clock.instant().isAfter(deadline);
        }
        return false;
    }
}
