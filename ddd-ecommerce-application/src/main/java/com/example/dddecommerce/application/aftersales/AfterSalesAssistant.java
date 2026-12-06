package com.example.dddecommerce.application.aftersales;

import com.example.dddecommerce.domain.aftersales.AfterSalesSuggestion;

/** 售后分诊端口：基础设施层可用 Spring AI 实现，也可用规则引擎实现。 */
public interface AfterSalesAssistant {

    AfterSalesSuggestion suggest(AfterSalesRequest request);
}
