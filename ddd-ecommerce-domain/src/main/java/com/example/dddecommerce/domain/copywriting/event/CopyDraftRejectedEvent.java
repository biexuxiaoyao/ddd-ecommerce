package com.example.dddecommerce.domain.copywriting.event;

import com.example.dddecommerce.domain.shared.event.AbstractDomainEvent;
import lombok.Getter;

/** 文案草稿被驳回：用于统计 AI 采纳率、回收提示词问题。 */
@Getter
public class CopyDraftRejectedEvent extends AbstractDomainEvent {

    private final String draftId;
    private final String productId;
    private final String reviewer;
    private final String reason;

    public CopyDraftRejectedEvent(String draftId, String productId, String reviewer, String reason) {
        this.draftId = draftId;
        this.productId = productId;
        this.reviewer = reviewer;
        this.reason = reason;
    }
}
