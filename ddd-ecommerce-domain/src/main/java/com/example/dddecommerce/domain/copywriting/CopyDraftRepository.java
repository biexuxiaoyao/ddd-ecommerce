package com.example.dddecommerce.domain.copywriting;

import java.util.Optional;

/** 文案草稿仓储：领域层定义能力，基础设施层决定存哪里。 */
public interface CopyDraftRepository {

    void save(CopyDraft draft);

    Optional<CopyDraft> find(CopyDraftId id);
}
