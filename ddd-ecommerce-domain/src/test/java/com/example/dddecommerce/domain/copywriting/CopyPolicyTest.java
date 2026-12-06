package com.example.dddecommerce.domain.copywriting;

import com.example.dddecommerce.domain.shared.DomainException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 文案合规规约：AI 越常见的错误，越要在这里拦住。 */
class CopyPolicyTest {

    private final CopyPolicy policy = new CopyPolicy();

    @Test
    void 合规文案通过() {
        ProductCopy copy = new ProductCopy("轻量通勤双肩包 15.6英寸",
                "采用耐磨面料与独立电脑仓，适合通勤与短途出行，多隔层设计方便收纳。",
                List.of("独立电脑仓", "耐磨面料"));
        assertDoesNotThrow(() -> policy.assertCompliant(copy));
    }

    @Test
    void 出现具体价格被拒绝() {
        ProductCopy copy = new ProductCopy("轻量通勤双肩包 15.6英寸",
                "采用耐磨面料与独立电脑仓，现在只要¥199元，适合通勤与短途出行。",
                List.of("独立电脑仓"));
        assertThrows(DomainException.class, () -> policy.assertCompliant(copy));
    }

    @Test
    void 绝对化用语被拒绝() {
        ProductCopy copy = new ProductCopy("全网最好的通勤双肩包",
                "采用耐磨面料与独立电脑仓，是通勤路上最好的选择，多隔层设计方便收纳。",
                List.of("独立电脑仓"));
        assertThrows(DomainException.class, () -> policy.assertCompliant(copy));
    }

    @Test
    void 联系方式被拒绝() {
        ProductCopy copy = new ProductCopy("轻量通勤双肩包 15.6英寸",
                "采用耐磨面料与独立电脑仓，适合通勤，详情加微信 xyz 咨询，多隔层方便收纳。",
                List.of("独立电脑仓"));
        assertThrows(DomainException.class, () -> policy.assertCompliant(copy));
    }

    @Test
    void 标题过短或过长被拒绝() {
        ProductCopy shortTitle = new ProductCopy("包",
                "采用耐磨面料与独立电脑仓，适合通勤与短途出行，多隔层设计方便收纳。",
                List.of("独立电脑仓"));
        assertTrue(policy.violations(shortTitle).stream().anyMatch(v -> v.contains("标题长度")));
        assertThrows(DomainException.class, () -> policy.assertCompliant(shortTitle));
    }
}
