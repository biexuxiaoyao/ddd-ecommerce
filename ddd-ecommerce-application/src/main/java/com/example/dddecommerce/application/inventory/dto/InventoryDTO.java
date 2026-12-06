package com.example.dddecommerce.application.inventory.dto;

import com.example.dddecommerce.domain.inventory.Inventory;

/** 库存查询结果。 */
public record InventoryDTO(String skuId, int available, int locked) {

    public static InventoryDTO from(Inventory inventory) {
        return new InventoryDTO(inventory.getId(), inventory.getAvailable(), inventory.getLocked());
    }
}
