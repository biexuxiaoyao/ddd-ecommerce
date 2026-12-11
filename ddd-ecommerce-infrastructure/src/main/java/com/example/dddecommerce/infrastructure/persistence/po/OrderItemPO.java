package com.example.dddecommerce.infrastructure.persistence.po;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** 订单项持久化对象（t_order_item，归属订单聚合）。 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "t_order_item")
public class OrderItemPO {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sku_id", length = 32)
    private String skuId;

    @Column(name = "product_id", length = 32)
    private String productId;

    @Column(name = "product_name", length = 128)
    private String productName;

    @Column(name = "unit_price", precision = 14, scale = 4)
    private BigDecimal unitPrice;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency = "CNY";

    private int quantity;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id")
    private OrderPO order;
}
