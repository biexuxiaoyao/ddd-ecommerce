package com.example.dddecommerce.infrastructure.persistence.po;

import com.example.dddecommerce.domain.catalog.ProductStatus;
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

import java.util.ArrayList;
import java.util.List;

/** 商品持久化对象。 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "t_product")
public class ProductPO {

    @Id
    @Column(name = "product_id", length = 32)
    private String productId;

    @Column(name = "seller_id", length = 64, updatable = false)
    private String sellerId;

    @Column(name = "name", length = 128)
    private String name;

    @Column(name = "description", length = 255)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20)
    private ProductStatus status;

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<SkuPO> skus = new ArrayList<>();
}
