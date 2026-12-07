package com.example.dddecommerce.bootstrap;

import com.example.dddecommerce.domain.catalog.Product;
import com.example.dddecommerce.domain.catalog.ProductFactory;
import com.example.dddecommerce.domain.catalog.ProductRepository;
import com.example.dddecommerce.domain.catalog.SkuData;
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
        if (!productRepository.findOnSale().isEmpty()) {
            return;
        }
        Product iphone = productFactory.create("iPhone 15", "Apple iPhone 15 旗舰手机", List.of(
                new SkuData("黑色/256GB", Money.ofYuan("5999.00")),
                new SkuData("白色/512GB", Money.ofYuan("6999.00"))));
        Product headphone = productFactory.create("索尼 WH-1000XM5 降噪耳机", "头戴式无线降噪耳机", List.of(
                new SkuData("黑色", Money.ofYuan("2299.00"))));
        Product cup = productFactory.create("米家保温杯 500ml", "316L不锈钢内胆保温杯", List.of(
                new SkuData("标准版", Money.ofYuan("99.00"))));
        productRepository.save(iphone);
        productRepository.save(headphone);
        productRepository.save(cup);

        seedStock(iphone, 50);
        seedStock(headphone, 100);
        seedStock(cup, 500);
    }

    private void seedStock(Product product, int quantity) {
        product.getSkus().forEach(sku ->
                inventoryRepository.save(Inventory.create(sku.getId().value(), quantity)));
    }
}
