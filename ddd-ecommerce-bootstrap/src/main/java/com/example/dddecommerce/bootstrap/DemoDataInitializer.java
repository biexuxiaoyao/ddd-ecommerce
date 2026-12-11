package com.example.dddecommerce.bootstrap;

import com.example.dddecommerce.domain.catalog.Product;
import com.example.dddecommerce.domain.catalog.ProductFactory;
import com.example.dddecommerce.domain.catalog.ProductId;
import com.example.dddecommerce.domain.catalog.ProductRepository;
import com.example.dddecommerce.domain.catalog.SkuData;
import com.example.dddecommerce.domain.catalog.SkuId;
import com.example.dddecommerce.domain.inventory.Inventory;
import com.example.dddecommerce.domain.inventory.InventoryRepository;
import com.example.dddecommerce.domain.shared.model.Money;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 演示数据初始化：内置 3 个商品 + SKU + 库存，启动后即可跑通全流程。
 */
@Component
@ConditionalOnProperty(name = "app.demo.seed", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class DemoDataInitializer implements CommandLineRunner {

    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final ProductFactory productFactory;

    @Override
    @Transactional
    public void run(String... args) {
        if (productRepository.find(ProductId.of("P1")).isPresent() || !productRepository.findOnSale().isEmpty()) {
            return;
        }
        var skuIds = List.of("S1", "S2", "S3", "S4").iterator();
        Product iphone = productFactory.create(ProductId.of("P1"), "seller-a", "iPhone 15", "Apple iPhone 15 旗舰手机", List.of(
                new SkuData("黑色/256GB", Money.ofYuan("5999.00")),
                new SkuData("白色/512GB", Money.ofYuan("6999.00"))), () -> SkuId.of(skuIds.next()));
        Product headphone = productFactory.create(ProductId.of("P2"), "seller-a", "索尼 WH-1000XM5 降噪耳机", "头戴式无线降噪耳机", List.of(
                new SkuData("黑色", Money.ofYuan("2299.00"))), () -> SkuId.of(skuIds.next()));
        Product cup = productFactory.create(ProductId.of("P3"), "seller-b", "米家保温杯 500ml", "316L不锈钢内胆保温杯", List.of(
                new SkuData("标准版", Money.ofYuan("99.00"))), () -> SkuId.of(skuIds.next()));
        productRepository.insert(iphone);
        productRepository.insert(headphone);
        productRepository.insert(cup);

        seedStock(iphone, 50);
        seedStock(headphone, 100);
        seedStock(cup, 500);
    }

    private void seedStock(Product product, int quantity) {
        product.getSkus().forEach(sku ->
                inventoryRepository.save(Inventory.create(sku.getId().value(), quantity)));
    }
}
