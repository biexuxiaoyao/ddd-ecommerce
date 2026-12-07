package com.example.dddecommerce.domain.order;

import com.example.dddecommerce.domain.shared.DomainException;

import java.util.List;

/**
 * 订单领域服务（Domain Service）。
 *
 * DDD 要点：当一条业务规则【不属于任何一个聚合】时（这里：同一买家待支付订单上限，
 * 需要统计多个订单聚合），就放到领域服务。领域服务是无状态的领域逻辑载体，
 * 与"应用服务"的区别：不含用例编排、事务、参数校验等应用层职责。
 */
public class OrderDomainService {

    private static final int MAX_PENDING_ORDERS = 10;

    private final OrderRepository orderRepository;
    private final OrderCancellationPolicy cancellationPolicy;

    public OrderDomainService(OrderRepository orderRepository, OrderCancellationPolicy cancellationPolicy) {
        this.orderRepository = orderRepository;
        this.cancellationPolicy = cancellationPolicy;
    }

    /** 跨聚合规则：同一买家的待支付订单不能超过上限。 */
    public void assertCustomerCanPlaceOrder(String customerId) {
        long pending = orderRepository.countByCustomerAndStatuses(customerId,
                List.of(OrderStatus.CREATED, OrderStatus.PAYMENT_PENDING));
        if (pending >= MAX_PENDING_ORDERS) {
            throw new DomainException("买家[" + customerId + "]待支付订单已达上限（" + MAX_PENDING_ORDERS + "笔），请先完成支付或取消");
        }
    }

    /** 通过规约校验订单是否可取消（规则细节在 OrderCancellationPolicy 中）。 */
    public void assertCancellable(Order order) {
        if (!cancellationPolicy.isSatisfiedBy(order)) {
            throw new InvalidOrderStateException("订单不满足取消条件（未发货，且已支付订单仅限支付后24小时内取消）");
        }
    }
}
