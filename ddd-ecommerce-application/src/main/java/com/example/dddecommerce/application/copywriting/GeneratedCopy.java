package com.example.dddecommerce.application.copywriting;

import java.util.List;

/**
 * AI 生成的原始结果（应用层契约）。
 * 注意：它还不是领域对象——先经合规规约校验，才能转成 {@code ProductCopy}。
 */
public record GeneratedCopy(String title, String description, List<String> sellingPoints,
                            String model, double confidence) {

    public GeneratedCopy {
        sellingPoints = sellingPoints == null ? List.of() : List.copyOf(sellingPoints);
    }
}
