package com.example.dddecommerce.domain.catalog.event;

import com.example.dddecommerce.domain.shared.event.AbstractDomainEvent;
import com.example.dddecommerce.domain.shared.model.Money;
import lombok.Getter;

/** SKU 价格变更事件。 */
@Getter
public class ProductPriceChangedEvent extends AbstractDomainEvent {

    private final String productId;
    private final String skuId;
    private final Money newPrice;

    public ProductPriceChangedEvent(String productId, String skuId, Money newPrice) {
        this.productId = productId;
        this.skuId = skuId;
        this.newPrice = newPrice;
    }
}
