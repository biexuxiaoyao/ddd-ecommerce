package com.example.dddecommerce.application.inventory;

import com.example.dddecommerce.application.access.CommerceAccess;
import com.example.dddecommerce.application.inventory.dto.InventoryDTO;
import com.example.dddecommerce.domain.catalog.ProductRepository;
import com.example.dddecommerce.domain.catalog.SkuId;
import com.example.dddecommerce.domain.inventory.InventoryRepository;
import com.example.dddecommerce.domain.shared.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 库存查询服务（CQRS 查询侧）。 */
@Service
@RequiredArgsConstructor
public class InventoryQueryService {

    private final InventoryRepository inventoryRepository;
    private final ProductRepository products;
    private final CommerceAccess access;

    @Transactional(readOnly = true)
    public InventoryDTO getStock(String skuId) {
        if (access.enabled()) {
            var product = products.findBySkuId(SkuId.of(skuId))
                    .orElseThrow(() -> new ResourceNotFoundException("SKU不存在: " + skuId));
            access.requireSeller(product.getSellerId());
        }
        return inventoryRepository.findBySkuId(skuId)
                .map(InventoryDTO::from)
                .orElseThrow(() -> new ResourceNotFoundException("SKU库存不存在: " + skuId));
    }
}
