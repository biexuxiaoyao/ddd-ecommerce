package com.example.dddecommerce.domain.copywriting.event;

import com.example.dddecommerce.domain.shared.event.AbstractDomainEvent;
import lombok.Getter;

/** 文案草稿审核通过：下游（商品发布/搜索索引）订阅后异步生效。 */
@Getter
public class CopyDraftApprovedEvent extends AbstractDomainEvent {

    private final String draftId;
    private final String productId;
    private final String reviewer;

    public CopyDraftApprovedEvent(String draftId, String productId, String reviewer) {
        this.draftId = draftId;
        this.productId = productId;
        this.reviewer = reviewer;
    }
}
