package com.example.dddecommerce.domain.copywriting;

import com.example.dddecommerce.domain.copywriting.event.CopyDraftApprovedEvent;
import com.example.dddecommerce.domain.copywriting.event.CopyDraftGeneratedEvent;
import com.example.dddecommerce.domain.copywriting.event.CopyDraftRejectedEvent;
import com.example.dddecommerce.domain.shared.AggregateRoot;
import com.example.dddecommerce.domain.shared.DomainException;
import lombok.Getter;

import java.time.Instant;

/**
 * 文案草稿聚合根（内容运营上下文）。
 *
 * 为什么 AI 产物要建模成"草稿"而不是直接写商品？
 * 1. AI 输出是【建议】而非【事实】，不可信，必须有人工确认这一业务动作；
 * 2. "待审核/已通过/已驳回"是真实的状态机，有非法流转需要守卫；
 * 3. 草稿是独立聚合，审核只改草稿，发布由领域事件驱动下游，
 *    避免"一次事务改两个聚合"。
 */
@Getter
public class CopyDraft extends AggregateRoot<CopyDraftId> {

    /** 低于该置信度直接拒绝生成：宁可让人写，也不让弱结果污染审核队列。 */
    public static final double MIN_CONFIDENCE = 0.6;

    private final CopyDraftId id;
    private final String productId;
    private final ProductCopy copy;
    private final String model;
    private final double confidence;
    private final Instant createdAt;
    private CopyDraftStatus status;
    private String reviewer;
    private String rejectReason;

    private CopyDraft(CopyDraftId id, String productId, ProductCopy copy, String model,
                      double confidence, CopyDraftStatus status, String reviewer,
                      String rejectReason, Instant createdAt) {
        this.id = id;
        this.productId = productId;
        this.copy = copy;
        this.model = model;
        this.confidence = confidence;
        this.status = status;
        this.reviewer = reviewer;
        this.rejectReason = rejectReason;
        this.createdAt = createdAt;
    }

    /** 工厂方法：生成一份待审核草稿，并记录"草稿已生成"事件。 */
    public static CopyDraft generate(String productId, ProductCopy copy, String model, double confidence) {
        if (productId == null || productId.isBlank()) {
            throw new DomainException("商品ID不能为空");
        }
        if (copy == null) {
            throw new DomainException("文案内容不能为空");
        }
        if (confidence < 0 || confidence > 1) {
            throw new DomainException("置信度必须在 0~1 之间: " + confidence);
        }
        if (confidence < MIN_CONFIDENCE) {
            throw new DomainException("AI 文案置信度不足（" + confidence + " < " + MIN_CONFIDENCE + "），请人工撰写");
        }
        CopyDraft draft = new CopyDraft(CopyDraftId.generate(), productId, copy, model,
                confidence, CopyDraftStatus.PENDING_REVIEW, null, null, Instant.now());
        draft.registerEvent(new CopyDraftGeneratedEvent(draft.id.value(), productId, model, confidence));
        return draft;
    }

    /** 仅供仓储重建使用。 */
    public static CopyDraft reconstitute(CopyDraftId id, String productId, ProductCopy copy, String model,
                                         double confidence, CopyDraftStatus status, String reviewer,
                                         String rejectReason, Instant createdAt) {
        return new CopyDraft(id, productId, copy, model, confidence, status, reviewer, rejectReason, createdAt);
    }

    /** 人工审核通过：只有待审核状态可以流转。 */
    public void approve(String reviewer) {
        requirePending();
        if (reviewer == null || reviewer.isBlank()) {
            throw new DomainException("审核人不能为空");
        }
        this.status = CopyDraftStatus.APPROVED;
        this.reviewer = reviewer;
        registerEvent(new CopyDraftApprovedEvent(id.value(), productId, reviewer));
    }

    /** 人工驳回：必须记录原因，便于评估 AI 质量与优化提示词。 */
    public void reject(String reviewer, String reason) {
        requirePending();
        if (reviewer == null || reviewer.isBlank()) {
            throw new DomainException("审核人不能为空");
        }
        if (reason == null || reason.isBlank()) {
            throw new DomainException("驳回原因不能为空");
        }
        this.status = CopyDraftStatus.REJECTED;
        this.reviewer = reviewer;
        this.rejectReason = reason;
        registerEvent(new CopyDraftRejectedEvent(id.value(), productId, reviewer, reason));
    }

    private void requirePending() {
        if (status != CopyDraftStatus.PENDING_REVIEW) {
            throw new DomainException("文案草稿当前状态为[" + status.getDescription() + "]，不能重复审核");
        }
    }

    @Override
    public CopyDraftId getId() {
        return id;
    }
}
