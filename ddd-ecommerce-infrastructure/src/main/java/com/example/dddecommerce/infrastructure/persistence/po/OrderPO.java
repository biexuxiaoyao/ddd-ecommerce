package com.example.dddecommerce.infrastructure.persistence.po;

import com.example.dddecommerce.domain.order.OrderStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * 订单持久化对象（PO / Persistence Object）。
 *
 * DDD 要点：【持久化模型 ≠ 领域模型】。
 * PO 面向数据库表结构设计；聚合（Order）面向业务设计。
 * 两者的互转收敛在 Converter 中，领域层完全不知道 PO 的存在。
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "t_order")
public class OrderPO {

    @Id
    @Column(name = "order_id", length = 32)
    private String orderId;

    @Column(name = "customer_id", length = 64)
    private String customerId;

    @Column(name = "seller_id", length = 64, updatable = false)
    private String sellerId;

    private String province;
    private String city;
    private String district;
    private String detail;

    @Column(name = "total_amount", precision = 14, scale = 4)
    private BigDecimal totalAmount;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency = "CNY";

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20)
    private OrderStatus status;

    private Instant createdAt;
    private Instant paidAt;
    private Instant shippedAt;
    private Instant completedAt;
    private Instant cancelledAt;
    private String cancelReason;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<OrderItemPO> items = new ArrayList<>();
}
