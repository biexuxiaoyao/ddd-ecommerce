package com.example.dddecommerce.infrastructure.persistence.po;

import com.example.dddecommerce.domain.inventory.ReservationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 库存占用记录持久化对象。 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "t_inventory_reservation",
        uniqueConstraints = @UniqueConstraint(name = "uk_reservation_order_sku", columnNames = {"order_id", "sku_id"}))
public class InventoryReservationPO {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", length = 32)
    private String orderId;

    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20)
    private ReservationStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sku_id")
    private InventoryPO inventory;
}
