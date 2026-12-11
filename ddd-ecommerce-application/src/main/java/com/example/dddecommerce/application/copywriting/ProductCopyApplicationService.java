package com.example.dddecommerce.application.copywriting;

import com.example.dddecommerce.application.access.CommerceAccess;
import com.example.dddecommerce.application.ai.AiOutputInvalidException;
import com.example.dddecommerce.domain.catalog.Product;
import com.example.dddecommerce.domain.catalog.ProductId;
import com.example.dddecommerce.domain.catalog.ProductRepository;
import com.example.dddecommerce.domain.catalog.Sku;
import com.example.dddecommerce.domain.copywriting.CopyDraft;
import com.example.dddecommerce.domain.copywriting.CopyDraftId;
import com.example.dddecommerce.domain.copywriting.CopyDraftRepository;
import com.example.dddecommerce.domain.copywriting.CopyPolicy;
import com.example.dddecommerce.domain.copywriting.ProductCopy;
import com.example.dddecommerce.domain.shared.ResourceNotFoundException;
import com.example.dddecommerce.domain.shared.event.DomainEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 文案生成用例编排。
 *
 * 顺序很重要：AI 调用 → 结构解析 → 合规校验 → 聚合不变量 → 落库 → 发事件。
 * 任何一步失败都不会产生"半成品草稿"，也不会让未校验内容进入审核队列。
 */
@Service
@RequiredArgsConstructor
public class ProductCopyApplicationService {

    private final ProductRepository productRepository;
    private final CopyDraftRepository copyDraftRepository;
    private final ProductCopyGenerator productCopyGenerator;
    private final CopyPolicy copyPolicy;
    private final DomainEventPublisher domainEventPublisher;
    private final CommerceAccess access;

    /** 用例：为指定商品生成一份待审核文案草稿。 */
    @Transactional
    public String generateDraft(String productId) {
        Product product = loadOwnedProduct(productId);

        CopyGenerationRequest request = new CopyGenerationRequest(
                product.getId().value(),
                product.getName(),
                product.getDescription(),
                product.getSkus().stream().map(Sku::getSpec).toList());

        GeneratedCopy generated = productCopyGenerator.generate(request);
        if (generated.confidence() < CopyDraft.MIN_CONFIDENCE) {
            throw new AiOutputInvalidException(
                    "AI 置信度不足（" + generated.confidence() + "），请调整提示词或人工撰写");
        }

        ProductCopy copy = new ProductCopy(generated.title(), generated.description(), generated.sellingPoints());
        copyPolicy.assertCompliant(copy);

        CopyDraft draft = CopyDraft.generate(productId, copy, generated.model(), generated.confidence());
        copyDraftRepository.save(draft);
        domainEventPublisher.publishAll(draft.pullDomainEvents());
        return draft.getId().value();
    }

    /** 用例：人工审核通过（AI 不能自己批准自己）。 */
    @Transactional
    public void approve(String draftId, String reviewer) {
        CopyDraft draft = loadDraft(draftId);
        draft.approve(access.sellerOr(reviewer));
        copyDraftRepository.save(draft);
        domainEventPublisher.publishAll(draft.pullDomainEvents());
    }

    /** 用例：人工驳回，并记录原因用于提示词迭代。 */
    @Transactional
    public void reject(String draftId, String reviewer, String reason) {
        CopyDraft draft = loadDraft(draftId);
        draft.reject(access.sellerOr(reviewer), reason);
        copyDraftRepository.save(draft);
        domainEventPublisher.publishAll(draft.pullDomainEvents());
    }

    /** 查询单份草稿（审核工作台使用）。 */
    public CopyDraft getDraft(String draftId) {
        return loadDraft(draftId);
    }

    private CopyDraft loadDraft(String draftId) {
        var draft = copyDraftRepository.find(CopyDraftId.of(draftId))
                .orElseThrow(() -> new ResourceNotFoundException("文案草稿不存在: " + draftId));
        if (access.enabled()) {
            loadOwnedProduct(draft.getProductId());
        }
        return draft;
    }

    private Product loadOwnedProduct(String productId) {
        var product = productRepository.find(ProductId.of(productId))
                .orElseThrow(() -> new ResourceNotFoundException("商品不存在: " + productId));
        access.requireSeller(product.getSellerId());
        return product;
    }
}
