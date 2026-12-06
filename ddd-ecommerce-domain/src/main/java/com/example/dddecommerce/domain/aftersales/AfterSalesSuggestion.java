package com.example.dddecommerce.domain.aftersales;

import com.example.dddecommerce.domain.shared.DomainException;

import java.util.List;

/**
 * 售后建议值对象：AI 只给"建议"，客服仍可改写后发送。
 *
 * @param intent     意图分类（白名单内）
 * @param confidence 模型自报置信度（演示用；生产应结合规则/检索证据，不可盲信）
 * @param reply      建议回复
 * @param escalate   是否必须转人工
 * @param notes      护栏触发的说明，便于客服理解为什么转人工
 */
public record AfterSalesSuggestion(AfterSalesIntent intent, double confidence,
                                   String reply, boolean escalate, List<String> notes) {

    public AfterSalesSuggestion {
        if (intent == null) {
            throw new DomainException("售后意图不能为空");
        }
        if (confidence < 0 || confidence > 1) {
            throw new DomainException("置信度必须在 0~1 之间: " + confidence);
        }
        if (reply == null || reply.isBlank()) {
            throw new DomainException("建议回复不能为空");
        }
        notes = notes == null ? List.of() : List.copyOf(notes);
    }
}
