package com.example.dddecommerce.domain.copywriting.event;

import com.example.dddecommerce.domain.shared.event.AbstractDomainEvent;
import lombok.Getter;

/** 文案草稿已生成：可被质量看板/审计订阅。 */
@Getter
public class CopyDraftGeneratedEvent extends AbstractDomainEvent {

    private final String draftId;
    private final String productId;
    private final String model;
    private final double confidence;

    public CopyDraftGeneratedEvent(String draftId, String productId, String model, double confidence) {
        this.draftId = draftId;
        this.productId = productId;
        this.model = model;
        this.confidence = confidence;
    }
}
