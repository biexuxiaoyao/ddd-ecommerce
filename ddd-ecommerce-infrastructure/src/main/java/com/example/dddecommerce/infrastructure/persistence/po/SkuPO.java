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

/** SKU 持久化对象。 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "t_sku")
public class SkuPO {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sku_id", length = 32, unique = true)
    private String skuId;

    @Column(name = "spec", length = 64)
    private String spec;

    @Column(name = "price", precision = 14, scale = 4)
    private BigDecimal price;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency = "CNY";

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id")
    private ProductPO product;
}
