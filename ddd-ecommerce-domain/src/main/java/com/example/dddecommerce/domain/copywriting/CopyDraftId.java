package com.example.dddecommerce.domain.copywriting;

import java.util.Objects;
import java.util.UUID;

/** 文案草稿标识。 */
public record CopyDraftId(String value) {

    public CopyDraftId {
        Objects.requireNonNull(value, "文案草稿ID不能为空");
    }

    public static CopyDraftId generate() {
        return new CopyDraftId("CD-" + UUID.randomUUID().toString().substring(0, 8));
    }

    public static CopyDraftId of(String value) {
        return new CopyDraftId(value);
    }
}
