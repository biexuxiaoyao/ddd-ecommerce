package com.example.dddecommerce.domain.catalog;

import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.Entity;
import com.example.dddecommerce.domain.shared.model.Money;
import lombok.Getter;

import java.util.Objects;

/**
 * SKU——商品聚合内的实体：一个商品下多个销售规格（如 黑色/256GB）。
 * 注意：SKU 的【库存数量不在本聚合】里，而是独立的库存上下文（见 README）。
 */
@Getter
public class Sku extends Entity<SkuId> {

    private final SkuId skuId;
    /** 规格描述，如 "黑色/256GB" */
    private String spec;
    private Money price;

    Sku(SkuId skuId, String spec, Money price) {
        Objects.requireNonNull(skuId, "SKU ID不能为空");
        Objects.requireNonNull(spec, "规格不能为空");
        if (price == null || !price.isPositive()) {
            throw new DomainException("SKU 价格必须大于零");
        }
        this.skuId = skuId;
        this.spec = spec;
        this.price = price;
    }

    /** 仅供基础设施层重建聚合使用。 */
    public static Sku reconstitute(SkuId skuId, String spec, Money price) {
        return new Sku(skuId, spec, price);
    }

    void changePrice(Money newPrice) {
        if (newPrice == null || !newPrice.isPositive()) {
            throw new DomainException("SKU 价格必须大于零");
        }
        this.price = newPrice;
    }

    @Override
    public SkuId getId() {
        return skuId;
    }
}
