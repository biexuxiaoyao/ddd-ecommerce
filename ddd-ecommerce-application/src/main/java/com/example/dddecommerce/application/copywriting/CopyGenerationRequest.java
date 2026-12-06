package com.example.dddecommerce.application.copywriting;

import java.util.List;

/**
 * 文案生成请求：只携带"写文案真正需要的上下文"。
 *
 * 设计要点：
 * 1. 不传用户手机号、收货地址等 PII——最小必要原则；
 * 2. 不传精确价格——价格属于商品上下文，AI 写进文案反而制造不一致；
 * 3. 这是应用层 DTO，不是领域对象：它描述"一次 AI 调用"，不表达业务规则。
 */
public record CopyGenerationRequest(String productId, String productName,
                                    String description, List<String> skuSpecs) {

    public CopyGenerationRequest {
        skuSpecs = skuSpecs == null ? List.of() : List.copyOf(skuSpecs);
    }
}
