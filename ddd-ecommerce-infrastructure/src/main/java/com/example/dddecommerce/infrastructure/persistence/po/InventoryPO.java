package com.example.dddecommerce.infrastructure.persistence.po;

import com.example.dddecommerce.domain.inventory.InventoryReservation;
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

/** 库存持久化对象（每个 SKU 一条聚合记录）。 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "t_inventory")
public class InventoryPO {

    @Id
    @Column(name = "sku_id", length = 32)
    private String skuId;

    private int available;

    private int locked;

    @OneToMany(mappedBy = "inventory", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<InventoryReservationPO> reservations = new ArrayList<>();
}
