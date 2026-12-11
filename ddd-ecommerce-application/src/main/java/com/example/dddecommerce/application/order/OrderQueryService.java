package com.example.dddecommerce.application.order;

import com.example.dddecommerce.application.access.CommerceAccess;
import com.example.dddecommerce.application.order.dto.OrderDetailDTO;
import com.example.dddecommerce.application.order.dto.OrderSummaryDTO;
import com.example.dddecommerce.application.order.dto.RefundProgressDTO;
import com.example.dddecommerce.domain.order.Order;
import com.example.dddecommerce.domain.order.OrderId;
import com.example.dddecommerce.domain.order.OrderRepository;
import com.example.dddecommerce.domain.payment.PaymentRepository;
import com.example.dddecommerce.domain.shared.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 订单查询服务——CQRS 的查询（Q）侧。
 *
 * DDD 要点：
 * 命令（修改聚合）与查询（组装 DTO）使用不同的入口，互不耦合：
 * 1. 查询侧不经过聚合业务方法，直接读仓储并装配 DTO；
 * 2. 生产演进路径：查询侧可换成独立的读库/ES 检索（读写分离），
 *    命令侧通过领域事件同步读模型（Eventual Consistency）。
 */
@Service
@RequiredArgsConstructor
public class OrderQueryService {

    private final OrderRepository orderRepository;
    private final PaymentRepository payments;
    private final CommerceAccess access;
    /**
     * 读侧端口：订单列表走投影查询，不加载聚合。
     *
     * 改造前的写法是 {@code orderRepository.findByCustomer(...)} 再转 DTO ——
     * 为了拿"明细条数"这一个整数，把整单连同全部订单项都加载成了领域对象。
     * 现在由 {@code JdbcOrderSummaries} 用单条 SQL 直接产出。
     */
    private final OrderSummaries orderSummaries;

    @Transactional(readOnly = true)
    public OrderDetailDTO getOrder(String orderId) {
        return OrderDetailDTO.from(findOwnedOrder(orderId));
    }

    @Transactional(readOnly = true)
    public RefundProgressDTO getRefundProgress(String orderId) {
        findOwnedOrder(orderId);
        return payments.findRefundByOrderId(orderId).map(RefundProgressDTO::from)
                .orElseGet(() -> RefundProgressDTO.notRequested(orderId));
    }

    @Transactional(readOnly = true)
    public List<OrderSummaryDTO> listCustomerOrders(String customerId) {
        access.requireBuyer(customerId);
        return orderSummaries.listByCustomer(customerId);
    }

    private Order findOwnedOrder(String orderId) {
        Order order = orderRepository.find(OrderId.of(orderId))
                .orElseThrow(() -> new ResourceNotFoundException("订单不存在: " + orderId));
        access.requireBuyer(order.getCustomerId());
        return order;
    }
}
