package com.example.dddecommerce.application.catalog;

import com.example.dddecommerce.application.catalog.dto.ProductDTO;
import com.example.dddecommerce.domain.catalog.ProductRepository;
import com.example.dddecommerce.domain.shared.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/** 商品查询服务（CQRS 查询侧）。 */
@Service
@RequiredArgsConstructor
public class ProductQueryService {

    private final ProductRepository productRepository;

    private final ProductDetails details;
    private final Optional<ProductDetailCache> cache;

    public ProductDTO getProduct(String productId) {
        Optional<ProductDTO> product = cache.isPresent()
                ? cache.get().read(productId, () -> details.find(productId)) : details.find(productId);
        return product.orElseThrow(() -> new ResourceNotFoundException("商品不存在: " + productId));
    }

    @Transactional(readOnly = true)
    public List<ProductDTO> listOnSaleProducts() {
        return productRepository.findOnSale().stream().map(ProductDTO::from).toList();
    }
}
