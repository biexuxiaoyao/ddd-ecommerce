package com.example.dddecommerce.infrastructure.ai;

import com.example.dddecommerce.application.ai.AiOutputInvalidException;
import com.example.dddecommerce.application.copywriting.GeneratedCopy;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;

/**
 * 文案 JSON 解析器：把"模型文本"变成"应用层契约"。
 * 解析失败属于模型输出问题（422），与网络故障（503）严格区分。
 */
public class CopyPayloadParser {

    private final ObjectMapper objectMapper;

    public CopyPayloadParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public GeneratedCopy parse(String raw, String model) {
        String json = AiJsonExtractor.extract(raw);
        CopyPayload payload;
        try {
            payload = objectMapper.readValue(json, CopyPayload.class);
        } catch (Exception e) {
            throw new AiOutputInvalidException("文案 JSON 解析失败: " + e.getMessage(), e);
        }
        if (payload.title() == null || payload.title().isBlank()
                || payload.description() == null || payload.description().isBlank()) {
            throw new AiOutputInvalidException("文案缺少 title 或 description 字段");
        }
        List<String> points = payload.sellingPoints() == null ? List.of() : payload.sellingPoints();
        double confidence = payload.confidence() == null ? 0.8 : payload.confidence();
        if (confidence < 0 || confidence > 1) {
            throw new AiOutputInvalidException("模型返回的置信度越界: " + confidence);
        }
        return new GeneratedCopy(payload.title().trim(), payload.description().trim(), points, model, confidence);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CopyPayload(String title, String description, List<String> sellingPoints, Double confidence) {
    }
}
