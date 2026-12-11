package com.example.dddecommerce.application.catalog.dto;

import com.example.dddecommerce.domain.catalog.Product;

import java.util.List;

/** 商品查询结果。 */
public record ProductDTO(String productId, String name, String description,
                         String status, String statusDesc, List<SkuDTO> skus) {

    /** 防御性拷贝，理由同 CartDTO。 */
    public ProductDTO {
        skus = skus == null ? null : List.copyOf(skus);
    }

    public static ProductDTO from(Product product) {
        return new ProductDTO(product.getId().value(), product.getName(), product.getDescription(),
                product.getStatus().name(), product.getStatus().getDescription(),
                product.getSkus().stream().map(SkuDTO::from).toList());
    }
}
