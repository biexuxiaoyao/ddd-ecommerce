package com.example.dddecommerce.application.copywriting.dto;

import com.example.dddecommerce.domain.copywriting.CopyDraft;

import java.time.Instant;
import java.util.List;

/** 文案草稿查询结果（审核工作台）。 */
public record CopyDraftDTO(String draftId, String productId, String title, String description,
                           List<String> sellingPoints, String model, double confidence,
                           String status, String statusDesc, String reviewer,
                           String rejectReason, Instant createdAt) {

    /** 防御性拷贝，理由同 CartDTO。 */
    public CopyDraftDTO {
        sellingPoints = sellingPoints == null ? null : List.copyOf(sellingPoints);
    }

    public static CopyDraftDTO from(CopyDraft draft) {
        return new CopyDraftDTO(
                draft.getId().value(),
                draft.getProductId(),
                draft.getCopy().title(),
                draft.getCopy().description(),
                draft.getCopy().sellingPoints(),
                draft.getModel(),
                draft.getConfidence(),
                draft.getStatus().name(),
                draft.getStatus().getDescription(),
                draft.getReviewer(),
                draft.getRejectReason(),
                draft.getCreatedAt());
    }
}
