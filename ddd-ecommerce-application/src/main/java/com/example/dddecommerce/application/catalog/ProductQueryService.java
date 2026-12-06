package com.example.dddecommerce.application.catalog;

import com.example.dddecommerce.application.catalog.dto.ProductDTO;
import com.example.dddecommerce.domain.catalog.Product;
import com.example.dddecommerce.domain.catalog.ProductId;
import com.example.dddecommerce.domain.catalog.ProductRepository;
import com.example.dddecommerce.domain.shared.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 商品查询服务（CQRS 查询侧）。 */
@Service
@RequiredArgsConstructor
public class ProductQueryService {

    private final ProductRepository productRepository;

    @Transactional(readOnly = true)
    public ProductDTO getProduct(String productId) {
        Product product = productRepository.find(ProductId.of(productId))
                .orElseThrow(() -> new ResourceNotFoundException("商品不存在: " + productId));
        return ProductDTO.from(product);
    }

    @Transactional(readOnly = true)
    public List<ProductDTO> listOnSaleProducts() {
        return productRepository.findOnSale().stream().map(ProductDTO::from).toList();
    }
}
