package com.example.dddecommerce.application.aftersales;

import java.util.List;

/** 售后分诊请求：只含工单文本与最小上下文。 */
public record AfterSalesRequest(String orderId, String message, List<String> orderItems) {

    public AfterSalesRequest {
        orderItems = orderItems == null ? List.of() : List.copyOf(orderItems);
    }
}
