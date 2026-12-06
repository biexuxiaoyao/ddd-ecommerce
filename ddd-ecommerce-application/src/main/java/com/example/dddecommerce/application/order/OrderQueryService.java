package com.example.dddecommerce.application.order;

import com.example.dddecommerce.application.order.dto.OrderDetailDTO;
import com.example.dddecommerce.application.order.dto.OrderSummaryDTO;
import com.example.dddecommerce.domain.order.Order;
import com.example.dddecommerce.domain.order.OrderId;
import com.example.dddecommerce.domain.order.OrderRepository;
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

    @Transactional(readOnly = true)
    public OrderDetailDTO getOrder(String orderId) {
        Order order = orderRepository.find(OrderId.of(orderId))
                .orElseThrow(() -> new ResourceNotFoundException("订单不存在: " + orderId));
        return OrderDetailDTO.from(order);
    }

    @Transactional(readOnly = true)
    public List<OrderSummaryDTO> listCustomerOrders(String customerId) {
        return orderRepository.findByCustomer(customerId).stream()
                .map(OrderSummaryDTO::from)
                .toList();
    }
}
