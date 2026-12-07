package com.example.dddecommerce.application.catalog;

import com.example.dddecommerce.application.catalog.dto.ProductDTO;

import java.util.Optional;
import java.util.function.Supplier;

public interface ProductDetailCache {

    Optional<ProductDTO> read(String productId, Supplier<Optional<ProductDTO>> loadFromDatabase);
}
