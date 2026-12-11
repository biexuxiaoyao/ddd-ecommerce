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
import jakarta.persistence.Version;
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

    /**
     * 乐观锁版本号。
     *
     * 由 Hibernate 管理：实体更新时自动拼 {@code WHERE version = ?} 并在成功后 +1。
     * 冲突时抛 {@code OptimisticLockException}（Spring 侧翻译为
     * {@code ObjectOptimisticLockingFailureException}），调用方必须开**新事务**重试 —
     * 原事务已被标记 rollback-only，就地重试一定会失败。
     *
     * 注意：批量 UPDATE（见 {@code InventoryJpaRepository.reserve}）绕过了实体，
     * Hibernate 不会替它递增版本号，必须在那条 SQL 里手动 +1。
     */
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "inventory", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<InventoryReservationPO> reservations = new ArrayList<>();
}
