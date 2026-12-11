package com.example.dddecommerce.application.catalog;

import com.example.dddecommerce.application.access.CommerceAccess;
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

import java.math.BigDecimal;
import java.util.List;
import java.util.regex.Pattern;

/** 商品应用服务（命令侧）。 */
@Service
@RequiredArgsConstructor
public class ProductApplicationService {

    private static final Pattern SKU_PRICE = Pattern.compile("[0-9]{1,10}(\\.[0-9]{1,4})?");

    private final ProductRepository productRepository;
    private final ProductFactory productFactory;
    private final DomainEventPublisher domainEventPublisher;
    private final ApplicationEventPublisher events;
    private final CommerceAccess access;

    /** 用例：商家创建商品。 */
    @Transactional
    public String createProduct(CreateProductCommand command) {
        List<SkuData> skuData = command.skus().stream()
                .map(sku -> new SkuData(sku.spec(), toPrice(sku.price(),
                        sku.currency() == null ? Money.DEFAULT_CURRENCY : sku.currency())))
                .toList();
        Product product = productFactory.create(access.sellerOr(null), command.name(), command.description(), skuData);
        productRepository.insert(product);
        publishChanges(product);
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
        Product product = loadProduct(productId);
        var id = SkuId.of(skuId);
        var sku = product.findSku(id).orElseThrow(() -> new DomainException("商品不存在 SKU " + skuId));
        product.changeSkuPrice(id, toPrice(price, sku.getPrice().currencyCode()));
        saveAndPublish(product);
    }

    private Money toPrice(String price, String currency) {
        if (price == null || !SKU_PRICE.matcher(price).matches()) {
            throw new DomainException("价格须使用最多 10 位整数和 4 位小数的十进制格式");
        }
        return Money.of(new BigDecimal(price), currency);
    }

    private void saveAndPublish(Product product) {
        productRepository.save(product);
        publishChanges(product);
    }

    private void publishChanges(Product product) {
        domainEventPublisher.publishAll(product.pullDomainEvents());
        events.publishEvent(new ProductDetailChanged(product.getId().value()));
    }

    private Product loadProduct(String productId) {
        var product = productRepository.findForUpdate(ProductId.of(productId))
                .orElseThrow(() -> new ResourceNotFoundException("商品不存在: " + productId));
        access.requireSeller(product.getSellerId());
        return product;
    }
}
