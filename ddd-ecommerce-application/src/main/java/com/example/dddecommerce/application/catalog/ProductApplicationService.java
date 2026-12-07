package com.example.dddecommerce.application.catalog;

import com.example.dddecommerce.application.catalog.dto.ProductDTO;
import com.example.dddecommerce.domain.catalog.Product;
import com.example.dddecommerce.domain.catalog.ProductFactory;
import com.example.dddecommerce.domain.catalog.ProductId;
import com.example.dddecommerce.domain.catalog.ProductRepository;
import com.example.dddecommerce.domain.catalog.SkuData;
import com.example.dddecommerce.domain.catalog.SkuId;
import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.ResourceNotFoundException;
import com.example.dddecommerce.domain.shared.event.DomainEventPublisher;
import com.example.dddecommerce.domain.shared.model.Money;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.regex.Pattern;

/** 商品应用服务（命令侧）。 */
@Service
@RequiredArgsConstructor
public class ProductApplicationService {

    private static final Pattern SKU_PRICE = Pattern.compile("[0-9]{1,10}(\\.[0-9]{1,2})?");

    private final ProductRepository productRepository;
    private final ProductFactory productFactory;
    private final DomainEventPublisher domainEventPublisher;
    private final ApplicationEventPublisher events;

    /** 用例：商家创建商品。 */
    @Transactional
    public String createProduct(CreateProductCommand command) {
        List<SkuData> skuData = command.skus().stream()
                .map(sku -> new SkuData(sku.spec(), Money.ofYuan(sku.price())))
                .toList();
        Product product = productFactory.create(command.name(), command.description(), skuData);
        saveAndPublish(product);
        return product.getId().value();
    }

    /** 用例：商家下架商品。 */
    @Transactional
    public void offShelf(String productId) {
        Product product = loadProduct(productId);
        product.offShelf();
        saveAndPublish(product);
    }

    /** 用例：商家上架商品。 */
    @Transactional
    public void onShelf(String productId) {
        Product product = loadProduct(productId);
        product.onShelf();
        saveAndPublish(product);
    }

    @Transactional
    public void changePrice(String productId, String skuId, String price) {
        if (price == null || !SKU_PRICE.matcher(price).matches()) {
            throw new DomainException("价格最多 10 位整数和 2 位小数");
        }
        Money newPrice = Money.ofYuan(price);
        Product product = loadProduct(productId);
        product.changeSkuPrice(SkuId.of(skuId), newPrice);
        saveAndPublish(product);
    }

    private void saveAndPublish(Product product) {
        productRepository.save(product);
        domainEventPublisher.publishAll(product.pullDomainEvents());
        events.publishEvent(new ProductDetailChanged(product.getId().value()));
    }

    private Product loadProduct(String productId) {
        return productRepository.findForUpdate(ProductId.of(productId))
                .orElseThrow(() -> new ResourceNotFoundException("商品不存在: " + productId));
    }
}
