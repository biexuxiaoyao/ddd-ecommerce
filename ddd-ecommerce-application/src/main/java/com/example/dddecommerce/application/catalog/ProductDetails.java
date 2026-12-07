package com.example.dddecommerce.application.catalog;

import com.example.dddecommerce.application.catalog.dto.ProductDTO;
import com.example.dddecommerce.domain.catalog.ProductId;
import com.example.dddecommerce.domain.catalog.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
class ProductDetails {

    private final ProductRepository products;

    /** 先结束查询事务，再将快照写入缓存。 */
    @Transactional(readOnly = true)
    public Optional<ProductDTO> find(String productId) {
        return products.find(ProductId.of(productId)).map(ProductDTO::from);
    }
}
