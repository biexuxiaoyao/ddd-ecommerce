package com.example.dddecommerce.application.cart;

import com.example.dddecommerce.application.access.CommerceAccess;
import com.example.dddecommerce.domain.cart.Cart;
import com.example.dddecommerce.domain.cart.CartItemData;
import com.example.dddecommerce.domain.cart.CartRepository;
import com.example.dddecommerce.domain.catalog.Product;
import com.example.dddecommerce.domain.catalog.ProductId;
import com.example.dddecommerce.domain.catalog.ProductRepository;
import com.example.dddecommerce.domain.catalog.Sku;
import com.example.dddecommerce.domain.catalog.SkuId;
import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 购物车应用服务。
 *
 * 说明：单体内部，购物车应用层直接复用商品上下文的仓储读取商品信息（务实选择）；
 * 拆分为微服务时，应改为"商品上下文查询 API 或事件快照 + 防腐层"，
 * 本案例在订单上下文中演示了完整的防腐层写法（ProductCatalogPort）。
 */
@Service
@RequiredArgsConstructor
public class CartApplicationService {

    private final CartRepository cartRepository;
    private final ProductRepository productRepository;
    private final CommerceAccess access;

    /** 用例：加入购物车。 */
    @Transactional
    public void addItem(AddCartItemCommand command) {
        access.requireBuyer(command.customerId());
        Product product = productRepository.find(ProductId.of(command.productId()))
                .orElseThrow(() -> new ResourceNotFoundException("商品不存在: " + command.productId()));
        Sku sku = product.findSku(SkuId.of(command.skuId()))
                .orElseThrow(() -> new ResourceNotFoundException("SKU不存在: " + command.skuId()));
        product.assertOnSale();
        Cart cart = cartRepository.findByCustomerId(command.customerId())
                .orElseGet(() -> Cart.create(command.customerId()));
        cart.addItem(new CartItemData(product.getId().value(), sku.getId().value(),
                product.getName(), sku.getPrice(), command.quantity()));
        cartRepository.save(cart);
    }

    /** 用例：修改条目数量。 */
    @Transactional
    public void changeQuantity(UpdateCartItemCommand command) {
        Cart cart = loadCart(command.customerId());
        cart.changeQuantity(command.skuId(), command.quantity());
        cartRepository.save(cart);
    }

    /** 用例：移除条目。 */
    @Transactional
    public void removeItem(String customerId, String skuId) {
        Cart cart = loadCart(customerId);
        cart.removeItem(skuId);
        cartRepository.save(cart);
    }

    /** 用例：清空购物车。 */
    @Transactional
    public void clear(String customerId) {
        Cart cart = loadCart(customerId);
        cart.clear();
        cartRepository.save(cart);
    }

    private Cart loadCart(String customerId) {
        access.requireBuyer(customerId);
        return cartRepository.findByCustomerId(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("购物车不存在: " + customerId));
    }
}
