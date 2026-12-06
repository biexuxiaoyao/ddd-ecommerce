package com.example.dddecommerce.domain.catalog.event;

import com.example.dddecommerce.domain.shared.event.AbstractDomainEvent;
import lombok.Getter;

/** 商品已创建事件（示例：搜索/推荐上下文可订阅以同步索引）。 */
@Getter
public class ProductCreatedEvent extends AbstractDomainEvent {

    private final String productId;
    private final String productName;

    public ProductCreatedEvent(String productId, String productName) {
        this.productId = productId;
        this.productName = productName;
    }
}
