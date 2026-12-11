package com.example.dddecommerce.domain.catalog;

import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.UUID;

final class CatalogId {

    private CatalogId() {
    }

    static String generate(String prefix) {
        UUID uuid = UUID.randomUUID();
        byte[] bytes = ByteBuffer.allocate(16).putLong(uuid.getMostSignificantBits())
                .putLong(uuid.getLeastSignificantBits()).array();
        return prefix + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
