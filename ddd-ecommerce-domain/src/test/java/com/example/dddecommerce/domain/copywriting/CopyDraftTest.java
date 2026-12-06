package com.example.dddecommerce.domain.copywriting;

import com.example.dddecommerce.domain.copywriting.event.CopyDraftApprovedEvent;
import com.example.dddecommerce.domain.copywriting.event.CopyDraftGeneratedEvent;
import com.example.dddecommerce.domain.shared.DomainException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 文案草稿状态机与不变量。 */
class CopyDraftTest {

    private ProductCopy validCopy() {
        return new ProductCopy("轻量通勤双肩包 15.6英寸",
                "采用耐磨面料与独立电脑仓，适合通勤与短途出行，多隔层设计方便收纳。",
                List.of("独立电脑仓", "耐磨面料"));
    }

    @Test
    void 生成后处于待审核状态并发布事件() {
        CopyDraft draft = CopyDraft.generate("P1", validCopy(), "mock", 0.9);

        assertEquals(CopyDraftStatus.PENDING_REVIEW, draft.getStatus());
        var events = draft.pullDomainEvents();
        assertEquals(1, events.size());
        assertInstanceOf(CopyDraftGeneratedEvent.class, events.get(0));
    }

    @Test
    void 审核通过后状态变更且不可重复审核() {
        CopyDraft draft = CopyDraft.generate("P1", validCopy(), "mock", 0.9);
        draft.pullDomainEvents();

        draft.approve("alice");

        assertEquals(CopyDraftStatus.APPROVED, draft.getStatus());
        assertEquals("alice", draft.getReviewer());
        assertInstanceOf(CopyDraftApprovedEvent.class, draft.pullDomainEvents().get(0));
        assertThrows(DomainException.class, () -> draft.approve("bob"));
    }

    @Test
    void 驳回必须填写原因() {
        CopyDraft draft = CopyDraft.generate("P1", validCopy(), "mock", 0.9);

        assertThrows(DomainException.class, () -> draft.reject("alice", " "));
        draft.reject("alice", "卖点与商品不符");
        assertEquals(CopyDraftStatus.REJECTED, draft.getStatus());
        assertEquals("卖点与商品不符", draft.getRejectReason());
    }

    @Test
    void 置信度过低拒绝生成() {
        assertThrows(DomainException.class,
                () -> CopyDraft.generate("P1", validCopy(), "mock", 0.59));
    }

    @Test
    void 置信度越界被拒绝() {
        assertThrows(DomainException.class,
                () -> CopyDraft.generate("P1", validCopy(), "mock", 1.2));
    }
}
