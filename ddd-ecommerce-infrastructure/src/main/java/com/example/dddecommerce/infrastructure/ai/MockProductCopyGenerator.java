package com.example.dddecommerce.infrastructure.ai;

import com.example.dddecommerce.application.copywriting.CopyGenerationRequest;
import com.example.dddecommerce.application.copywriting.GeneratedCopy;
import com.example.dddecommerce.application.copywriting.ProductCopyGenerator;

import java.util.ArrayList;
import java.util.List;

/**
 * 确定性文案生成器：默认启用，无需 API Key、无网络、可重复。
 *
 * 它的存在不是为了"假装有 AI"，而是为了让整个应用（含演示与测试）
 * 在没有外部依赖时也能跑通完整业务闭环；真实模型通过配置切换。
 */
public class MockProductCopyGenerator implements ProductCopyGenerator {

    @Override
    public GeneratedCopy generate(CopyGenerationRequest request) {
        String name = request.productName() == null ? "商品" : request.productName();
        String firstSpec = request.skuSpecs().isEmpty() ? "标准款" : request.skuSpecs().get(0);
        String title = (name + "｜" + firstSpec + " 品质优选");
        if (title.length() > 60) {
            title = title.substring(0, 60);
        }
        if (title.length() < 4) {
            title = "优选好物推荐";
        }

        String description = "「" + name + "」提供 " + String.join("、", request.skuSpecs())
                + " 等多种规格，兼顾日常使用与品质体验。下单前请确认规格与配送信息，"
                + "具体售后规则以商品页说明为准。";
        if (description.length() < 20) {
            description = "「" + name + "」品质优选，多规格可选，适合日常使用，具体以商品页说明为准。";
        }

        List<String> points = new ArrayList<>();
        request.skuSpecs().stream().limit(3).forEach(spec -> points.add("规格可选：" + spec));
        if (points.isEmpty()) {
            points.add("多场景适用，日常优选");
        }
        return new GeneratedCopy(title, description, points, "mock-deterministic", 0.92);
    }
}
