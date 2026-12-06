package com.example.dddecommerce.interfaces.web;

import com.example.dddecommerce.application.inventory.InventoryQueryService;
import com.example.dddecommerce.application.inventory.dto.InventoryDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 库存查询接口（库存上下文的对外入口）。 */
@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryQueryService inventoryQueryService;

    /** 查询 SKU 库存（可用/锁定）。 */
    @GetMapping("/{skuId}")
    public ApiResponse<InventoryDTO> getStock(@PathVariable String skuId) {
        return ApiResponse.ok(inventoryQueryService.getStock(skuId));
    }
}
