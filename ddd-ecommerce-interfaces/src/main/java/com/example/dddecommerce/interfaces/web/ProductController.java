package com.example.dddecommerce.interfaces.web;

import com.example.dddecommerce.application.catalog.CreateProductCommand;
import com.example.dddecommerce.application.catalog.ProductApplicationService;
import com.example.dddecommerce.application.catalog.ProductQueryService;
import com.example.dddecommerce.application.catalog.dto.ProductDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 商品接口（商品上下文的对外入口）。 */
@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductApplicationService productApplicationService;
    private final ProductQueryService productQueryService;

    /** 创建商品（含SKU）。 */
    @PostMapping
    public ApiResponse<String> createProduct(@RequestBody CreateProductCommand command) {
        return ApiResponse.ok(productApplicationService.createProduct(command));
    }

    @PatchMapping("/{productId}/skus/{skuId}/price")
    public ApiResponse<Void> changePrice(@PathVariable String productId, @PathVariable String skuId,
                                         @RequestBody ChangePrice command) {
        productApplicationService.changePrice(productId, skuId, command.price());
        return ApiResponse.ok(null);
    }

    public record ChangePrice(String price) {
    }

    /** 商品详情。 */
    @GetMapping("/{productId}")
    public ApiResponse<ProductDTO> getProduct(@PathVariable String productId) {
        return ApiResponse.ok(productQueryService.getProduct(productId));
    }

    /** 在售商品列表。 */
    @GetMapping
    public ApiResponse<List<ProductDTO>> listOnSale() {
        return ApiResponse.ok(productQueryService.listOnSaleProducts());
    }
}
