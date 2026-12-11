package com.example.dddecommerce.domain.catalog;

import com.example.dddecommerce.domain.shared.AggregateRoot;
import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.model.Money;
import com.example.dddecommerce.domain.catalog.event.ProductCreatedEvent;
import com.example.dddecommerce.domain.catalog.event.ProductPriceChangedEvent;
import lombok.Getter;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 商品聚合根（目录上下文）。
 *
 * DDD 要点：
 * 1. 商品是"目录"语境下的聚合：名字、描述、规格、价格、上下架状态；
 * 2. 业务行为（改价、上下架）内聚在聚合上，并注册领域事件；
 * 3. 库存数量不在此聚合——那是库存上下文的事（避免上帝聚合）。
 */
@Getter
public class Product extends AggregateRoot<ProductId> {

    private final ProductId id;
    private final String sellerId;
    private String name;
    private String description;
    private ProductStatus status;
    private final List<Sku> skus = new ArrayList<>();

    Product(ProductId id, String sellerId, String name, String description, List<Sku> skus) {
        Objects.requireNonNull(id, "商品ID不能为空");
        if (name == null || name.isBlank()) {
            throw new DomainException("商品名称不能为空");
        }
        if (skus == null || skus.isEmpty()) {
            throw new DomainException("商品至少要有一个SKU");
        }
        this.id = id;
        this.sellerId = sellerId;
        this.name = name;
        this.description = description;
        this.skus.addAll(skus);
        this.status = ProductStatus.ON_SALE;
    }

    /** 仅供基础设施层重建聚合使用。 */
    public static Product reconstitute(ProductId id, String sellerId, String name, String description,
                                       ProductStatus status, List<Sku> skus) {
        Product product = new Product(id, sellerId, name, description, skus);
        product.status = status;
        return product;
    }

    /** 包内可见：由 ProductFactory 在创建聚合后调用，注册"商品已创建"事件。 */
    void registerCreationEvent() {
        registerEvent(new ProductCreatedEvent(id.value(), name));
    }

    /** 下架商品。 */
    public void offShelf() {
        if (status != ProductStatus.ON_SALE) {
            throw new DomainException("商品[" + name + "]当前不是在售状态，无法下架");
        }
        this.status = ProductStatus.OFF_SALE;
    }

    /** 上架商品。 */
    public void onShelf() {
        if (status != ProductStatus.OFF_SALE) {
            throw new DomainException("商品[" + name + "]当前不是下架状态，无法上架");
        }
        this.status = ProductStatus.ON_SALE;
    }

    /** 修改 SKU 价格，并注册价格变更事件。 */
    public void changeSkuPrice(SkuId skuId, Money newPrice) {
        Sku sku = findSku(skuId).orElseThrow(() -> new DomainException("商品[" + name + "]不存在SKU: " + skuId.value()));
        sku.changePrice(newPrice);
        registerEvent(new ProductPriceChangedEvent(id.value(), skuId.value(), newPrice));
    }

    public Optional<Sku> findSku(SkuId skuId) {
        return skus.stream().filter(s -> s.getId().equals(skuId)).findFirst();
    }

    /** 在售校验：被订单上下文经防腐层调用（在售是【商品上下文】的规则）。 */
    public void assertOnSale() {
        if (status != ProductStatus.ON_SALE) {
            throw new DomainException("商品[" + name + "]已下架，无法下单");
        }
    }

    @Override
    public ProductId getId() {
        return id;
    }
}
