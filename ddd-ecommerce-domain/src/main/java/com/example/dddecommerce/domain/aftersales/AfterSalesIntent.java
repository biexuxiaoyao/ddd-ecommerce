package com.example.dddecommerce.domain.aftersales;

/**
 * 售后意图白名单。
 * AI 只能在这个封闭集合里做分类，输出集合外的值一律视为无效输出——
 * 这是"结构化输出 + 有限状态"比自由文本更可控的原因。
 */
public enum AfterSalesIntent {

    REFUND("退款"),
    RETURN("退货"),
    LOGISTICS("物流"),
    QUALITY("质量问题"),
    INVOICE("发票"),
    OTHER("其他");

    private final String description;

    AfterSalesIntent(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
