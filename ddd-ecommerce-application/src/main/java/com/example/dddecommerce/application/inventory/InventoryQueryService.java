package com.example.dddecommerce.application.inventory;

import com.example.dddecommerce.application.inventory.dto.InventoryDTO;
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

    @Transactional(readOnly = true)
    public InventoryDTO getStock(String skuId) {
        return inventoryRepository.findBySkuId(skuId)
                .map(InventoryDTO::from)
                .orElseThrow(() -> new ResourceNotFoundException("SKU库存不存在: " + skuId));
    }
}
