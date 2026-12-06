package com.example.dddecommerce.infrastructure.ai;

import com.example.dddecommerce.application.ai.AiOutputInvalidException;
import com.example.dddecommerce.application.copywriting.GeneratedCopy;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 模型输出解析：宽容提取、严格校验。 */
class CopyPayloadParserTest {

    private final CopyPayloadParser parser = new CopyPayloadParser(new ObjectMapper());

    @Test
    void 解析带Markdown围栏的JSON() {
        String raw = """
                ```json
                {"title":"轻量通勤双肩包","description":"耐磨面料与独立电脑仓，适合通勤与短途出行。","sellingPoints":["独立电脑仓"],"confidence":0.9}
                ```
                """;

        GeneratedCopy copy = parser.parse(raw, "gpt-test");

        assertEquals("轻量通勤双肩包", copy.title());
        assertEquals("gpt-test", copy.model());
        assertTrue(copy.confidence() > 0.8);
    }

    @Test
    void 忽略模型多返回的字段() {
        String raw = "{\"title\":\"轻量通勤双肩包\",\"description\":\"耐磨面料与独立电脑仓，适合通勤与短途出行。\","
                + "\"sellingPoints\":[\"独立电脑仓\"],\"confidence\":0.8,\"extra\":\"ignored\"}";

        assertEquals("轻量通勤双肩包", parser.parse(raw, "m").title());
    }

    @Test
    void 非JSON内容被拒绝() {
        assertThrows(AiOutputInvalidException.class, () -> parser.parse("抱歉，我无法生成。", "m"));
    }

    @Test
    void 缺少标题被拒绝() {
        String raw = "{\"description\":\"耐磨面料与独立电脑仓，适合通勤与短途出行。\"}";
        assertThrows(AiOutputInvalidException.class, () -> parser.parse(raw, "m"));
    }

    @Test
    void 置信度越界被拒绝() {
        String raw = "{\"title\":\"轻量通勤双肩包\",\"description\":\"耐磨面料与独立电脑仓，适合通勤与短途出行。\","
                + "\"sellingPoints\":[\"独立电脑仓\"],\"confidence\":1.7}";
        assertThrows(AiOutputInvalidException.class, () -> parser.parse(raw, "m"));
    }
}
