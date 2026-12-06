package com.example.dddecommerce.infrastructure.ai;

import com.example.dddecommerce.application.ai.AiOutputInvalidException;

/**
 * 从模型输出中提取 JSON。
 *
 * 现实情况：即使提示词要求"只输出 JSON"，模型仍可能包 Markdown 代码块、
 * 加前后解释。解析器必须先做"宽容提取"，再交给 Jackson 严格反序列化；
 * 提取失败一律视为无效输出，绝不猜测、绝不把原文当结果。
 */
public final class AiJsonExtractor {

    private AiJsonExtractor() {
    }

    public static String extract(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new AiOutputInvalidException("AI 返回内容为空");
        }
        String text = raw.trim();
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end < start) {
            throw new AiOutputInvalidException("AI 返回内容中未找到 JSON 对象: " + abbreviate(text));
        }
        return text.substring(start, end + 1);
    }

    private static String abbreviate(String text) {
        return text.length() <= 120 ? text : text.substring(0, 120) + "...";
    }
}
