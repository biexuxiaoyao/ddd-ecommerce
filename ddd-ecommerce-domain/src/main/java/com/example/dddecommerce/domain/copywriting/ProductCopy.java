package com.example.dddecommerce.domain.copywriting;

import com.example.dddecommerce.domain.shared.DomainException;

import java.util.List;

/**
 * 商品文案值对象：AI 产出经过解析后的结构化结果。
 *
 * DDD 要点：
 * 1. 值对象不可变、按值判等，天然适合表达"一次生成结果"；
 * 2. 这里只做结构性校验（非空），合规性校验交给 {@link CopyPolicy}——
 *    结构合法 ≠ 业务合规，两类规则要分开演进、分开测试。
 */
public record ProductCopy(String title, String description, List<String> sellingPoints) {

    public ProductCopy {
        if (title == null || title.isBlank()) {
            throw new DomainException("文案标题不能为空");
        }
        if (description == null || description.isBlank()) {
            throw new DomainException("文案描述不能为空");
        }
        sellingPoints = sellingPoints == null ? List.of() : List.copyOf(sellingPoints);
    }
}
