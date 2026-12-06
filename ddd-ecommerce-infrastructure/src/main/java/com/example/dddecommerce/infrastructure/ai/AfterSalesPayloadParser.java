package com.example.dddecommerce.infrastructure.ai;

import com.example.dddecommerce.application.ai.AiOutputInvalidException;
import com.example.dddecommerce.domain.aftersales.AfterSalesIntent;
import com.example.dddecommerce.domain.aftersales.AfterSalesSuggestion;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;

/** 售后分诊 JSON 解析器：意图必须落在白名单内，未知意图降级为 OTHER 并转人工。 */
public class AfterSalesPayloadParser {

    private final ObjectMapper objectMapper;

    public AfterSalesPayloadParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public AfterSalesSuggestion parse(String raw) {
        String json = AiJsonExtractor.extract(raw);
        Payload payload;
        try {
            payload = objectMapper.readValue(json, Payload.class);
        } catch (Exception e) {
            throw new AiOutputInvalidException("售后分诊 JSON 解析失败: " + e.getMessage(), e);
        }
        if (payload.reply() == null || payload.reply().isBlank()) {
            throw new AiOutputInvalidException("售后分诊缺少 reply 字段");
        }

        double confidence = payload.confidence() == null ? 0.5 : payload.confidence();
        if (confidence < 0 || confidence > 1) {
            throw new AiOutputInvalidException("模型返回的置信度越界: " + confidence);
        }

        AfterSalesIntent intent;
        try {
            intent = AfterSalesIntent.valueOf(String.valueOf(payload.intent()).trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            intent = AfterSalesIntent.OTHER;
            confidence = Math.min(confidence, 0.3);
        }

        List<String> notes = payload.notes() == null ? List.of() : payload.notes();
        boolean escalate = Boolean.TRUE.equals(payload.escalate());
        return new AfterSalesSuggestion(intent, confidence, payload.reply().trim(), escalate, notes);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Payload(String intent, Double confidence, String reply, Boolean escalate, List<String> notes) {
    }
}
