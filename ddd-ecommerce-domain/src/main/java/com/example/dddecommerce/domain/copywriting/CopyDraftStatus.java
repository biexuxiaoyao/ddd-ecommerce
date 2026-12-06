package com.example.dddecommerce.domain.copywriting;

/** 文案草稿状态机：生成后必须人工审核，AI 不能直接把内容发布上线。 */
public enum CopyDraftStatus {

    PENDING_REVIEW("待审核"),
    APPROVED("已通过"),
    REJECTED("已驳回");

    private final String description;

    CopyDraftStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
