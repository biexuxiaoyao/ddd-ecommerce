package com.example.dddecommerce.infrastructure.ai;

import com.example.dddecommerce.domain.copywriting.CopyDraft;
import com.example.dddecommerce.domain.copywriting.CopyDraftId;
import com.example.dddecommerce.domain.copywriting.CopyDraftRepository;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 内存版草稿仓储（教学演示用）。
 * 生产替换为 JPA 实现即可，领域层与用例代码不需要改——这就是仓储接口的价值。
 */
public class InMemoryCopyDraftRepository implements CopyDraftRepository {

    private final ConcurrentMap<String, CopyDraft> store = new ConcurrentHashMap<>();

    @Override
    public void save(CopyDraft draft) {
        store.put(draft.getId().value(), draft);
    }

    @Override
    public Optional<CopyDraft> find(CopyDraftId id) {
        return Optional.ofNullable(store.get(id.value()));
    }
}
