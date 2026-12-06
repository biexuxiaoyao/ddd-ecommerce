package com.example.dddecommerce.domain.aftersales;

import com.example.dddecommerce.domain.shared.DomainException;

import java.util.ArrayList;
import java.util.List;

/**
 * 售后回复护栏。
 *
 * 三条规则：
 * 1. 不得向客户作出赔偿/退款承诺（AI 没有这个权限）；
 * 2. 置信度不足或意图不明时必须转人工；
 * 3. 回复长度受限，避免把模型幻觉整段发给客户。
 *
 * 面试可讲：为什么不用提示词约束？提示词会被注入绕过，领域校验不会。
 */
public class AfterSalesPolicy {

    public static final double MIN_CONFIDENCE = 0.65;
    public static final int MAX_REPLY_LENGTH = 300;

    private static final List<String> FORBIDDEN_PROMISES = List.of(
            "保证退款", "一定退款", "百分百退款", "承诺赔偿", "全额退款", "立即到账", "肯定能退");

    /** 对 AI 建议做"收紧"处理：只能升级为转人工，不能降低风险。 */
    public AfterSalesSuggestion review(AfterSalesSuggestion suggestion) {
        if (suggestion.reply().length() > MAX_REPLY_LENGTH) {
            throw new DomainException("AI 回复过长（" + suggestion.reply().length() + " > " + MAX_REPLY_LENGTH + "）");
        }
        for (String phrase : FORBIDDEN_PROMISES) {
            if (suggestion.reply().contains(phrase)) {
                throw new DomainException("AI 回复包含越权承诺[" + phrase + "]，已拦截");
            }
        }

        List<String> notes = new ArrayList<>(suggestion.notes());
        boolean escalate = suggestion.escalate();
        if (suggestion.confidence() < MIN_CONFIDENCE) {
            escalate = true;
            notes.add("置信度 " + suggestion.confidence() + " 低于阈值 " + MIN_CONFIDENCE + "，转人工");
        }
        if (suggestion.intent() == AfterSalesIntent.OTHER) {
            escalate = true;
            notes.add("意图无法归类，转人工");
        }
        return new AfterSalesSuggestion(suggestion.intent(), suggestion.confidence(),
                suggestion.reply(), escalate, notes);
    }
}
