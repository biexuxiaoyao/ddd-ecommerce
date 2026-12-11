package com.example.dddecommerce.application.copywriting;

import com.example.dddecommerce.application.access.CommerceAccess;
import com.example.dddecommerce.application.ai.AiOutputInvalidException;
import com.example.dddecommerce.domain.catalog.Product;
import com.example.dddecommerce.domain.catalog.ProductFactory;
import com.example.dddecommerce.domain.catalog.ProductId;
import com.example.dddecommerce.domain.catalog.ProductRepository;
import com.example.dddecommerce.domain.catalog.SkuId;
import com.example.dddecommerce.domain.catalog.SkuData;
import com.example.dddecommerce.domain.copywriting.CopyDraft;
import com.example.dddecommerce.domain.copywriting.CopyDraftId;
import com.example.dddecommerce.domain.copywriting.CopyDraftRepository;
import com.example.dddecommerce.domain.copywriting.CopyDraftStatus;
import com.example.dddecommerce.domain.copywriting.CopyPolicy;
import com.example.dddecommerce.domain.copywriting.event.CopyDraftApprovedEvent;
import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.event.DomainEvent;
import com.example.dddecommerce.domain.shared.event.DomainEventPublisher;
import com.example.dddecommerce.domain.shared.model.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 应用服务编排：AI → 校验 → 聚合 → 落库 → 事件，任一步失败都不留脏数据。 */
class ProductCopyApplicationServiceTest {

    private FakeProductRepository products;
    private FakeCopyDraftRepository drafts;
    private RecordingPublisher publisher;
    private StubGenerator generator;
    private ProductCopyApplicationService service;
    private String productId;

    @BeforeEach
    void setUp() {
        Product product = new ProductFactory().create("轻量通勤双肩包",
                "15.6英寸电脑仓，耐磨面料，适合通勤。",
                List.of(new SkuData("黑色", Money.ofYuan("199.00")),
                        new SkuData("灰色", Money.ofYuan("199.00"))));
        products = new FakeProductRepository(product);
        drafts = new FakeCopyDraftRepository();
        publisher = new RecordingPublisher();
        generator = new StubGenerator();
        service = new ProductCopyApplicationService(products, drafts, generator, new CopyPolicy(), publisher,
                new CommerceAccess(Optional.empty()));
        productId = product.getId().value();
    }

    @Test
    void 生成草稿时携带商品上下文并发布事件() {
        String draftId = service.generateDraft(productId);

        assertTrue(drafts.find(CopyDraftId.of(draftId)).isPresent());
        assertEquals("轻量通勤双肩包", generator.lastRequest.productName());
        assertEquals(List.of("黑色", "灰色"), generator.lastRequest.skuSpecs());
        assertEquals(CopyDraftStatus.PENDING_REVIEW, drafts.find(CopyDraftId.of(draftId)).orElseThrow().getStatus());
        assertEquals(1, publisher.events.size());
    }

    @Test
    void 不合规文案不会落库() {
        generator.result = new GeneratedCopy("轻量通勤双肩包",
                "15.6英寸电脑仓耐磨面料，现在只要¥199元，适合通勤使用。",
                List.of("大容量"), "mock", 0.9);

        assertThrows(DomainException.class, () -> service.generateDraft(productId));
        assertTrue(drafts.store.isEmpty());
    }

    @Test
    void 低置信度直接拒绝且不落库() {
        generator.result = new GeneratedCopy("轻量通勤双肩包",
                "15.6英寸电脑仓耐磨面料，适合通勤与短途出行，多隔层方便收纳。",
                List.of("大容量"), "mock", 0.4);

        assertThrows(AiOutputInvalidException.class, () -> service.generateDraft(productId));
        assertTrue(drafts.store.isEmpty());
    }

    @Test
    void 审核通过后发布草稿通过事件() {
        String draftId = service.generateDraft(productId);
        publisher.events.clear();

        service.approve(draftId, "alice");

        assertEquals(CopyDraftStatus.APPROVED, drafts.find(CopyDraftId.of(draftId)).orElseThrow().getStatus());
        assertInstanceOf(CopyDraftApprovedEvent.class, publisher.events.get(0));
    }

    @Test
    void 重复审核被聚合拒绝() {
        String draftId = service.generateDraft(productId);
        service.approve(draftId, "alice");

        assertThrows(DomainException.class, () -> service.approve(draftId, "bob"));
    }

    @Test
    void 商品不存在时报错() {
        assertThrows(RuntimeException.class, () -> service.generateDraft("P-404"));
    }

    @Test
    void 驳回记录原因且不再可审核() {
        String draftId = service.generateDraft(productId);
        service.reject(draftId, "alice", "卖点与商品不符");

        CopyDraft draft = drafts.find(CopyDraftId.of(draftId)).orElseThrow();
        assertEquals(CopyDraftStatus.REJECTED, draft.getStatus());
        assertFalse(draft.getRejectReason().isBlank());
        assertThrows(DomainException.class, () -> draft.approve("bob"));
    }

    // ---------- 测试替身 ----------

    static class StubGenerator implements ProductCopyGenerator {
        GeneratedCopy result = new GeneratedCopy("轻量通勤双肩包 黑色",
                "15.6英寸独立电脑仓，耐磨面料，适合通勤与短途出行，多隔层设计方便收纳。",
                List.of("独立电脑仓", "耐磨面料"), "mock", 0.9);
        CopyGenerationRequest lastRequest;

        @Override
        public GeneratedCopy generate(CopyGenerationRequest request) {
            this.lastRequest = request;
            return result;
        }
    }

    static class FakeProductRepository implements ProductRepository {
        private final Map<String, Product> store = new HashMap<>();

        FakeProductRepository(Product product) {
            store.put(product.getId().value(), product);
        }

        @Override
        public void insert(Product product) {
            save(product);
        }

        @Override
        public void save(Product product) {
            store.put(product.getId().value(), product);
        }

        @Override
        public Optional<Product> find(ProductId id) {
            return Optional.ofNullable(store.get(id.value()));
        }

        @Override
        public Optional<Product> findForUpdate(ProductId id) {
            return find(id);
        }

        @Override
        public Optional<Product> findBySkuId(SkuId id) {
            return store.values().stream().filter(product -> product.findSku(id).isPresent()).findFirst();
        }

        @Override
        public List<Product> findOnSale() {
            return List.copyOf(store.values());
        }
    }

    static class FakeCopyDraftRepository implements CopyDraftRepository {
        private final Map<String, CopyDraft> store = new HashMap<>();

        @Override
        public void save(CopyDraft draft) {
            store.put(draft.getId().value(), draft);
        }

        @Override
        public Optional<CopyDraft> find(CopyDraftId id) {
            return Optional.ofNullable(store.get(id.value()));
        }
    }

    static class RecordingPublisher implements DomainEventPublisher {
        private final List<DomainEvent> events = new ArrayList<>();

        @Override
        public void publish(DomainEvent event) {
            events.add(event);
        }
    }
}
