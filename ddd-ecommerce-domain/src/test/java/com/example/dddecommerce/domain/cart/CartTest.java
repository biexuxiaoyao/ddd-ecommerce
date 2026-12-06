package com.example.dddecommerce.domain.cart;

import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.model.Money;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 购物车聚合单元测试。 */
class CartTest {

    private CartItemData item(String skuId, String price, int quantity) {
        return new CartItemData("P1", skuId, "iPhone 15", Money.ofYuan(price), quantity);
    }

    @Test
    void 相同SKU自动合并数量() {
        Cart cart = Cart.create("u001");
        cart.addItem(item("S1", "99.00", 1));
        cart.addItem(item("S1", "99.00", 2));
        assertEquals(1, cart.getItems().size());
        assertEquals(3, cart.getItems().get(0).getQuantity());
    }

    @Test
    void 修改数量与移除条目() {
        Cart cart = Cart.create("u001");
        cart.addItem(item("S1", "99.00", 1));
        cart.changeQuantity("S1", 5);
        assertEquals(5, cart.getItems().get(0).getQuantity());
        cart.removeItem("S1");
        assertTrue(cart.getItems().isEmpty());
        assertEquals(Money.zero(), cart.totalAmount());
    }

    @Test
    void 单SKU数量超限被拒绝() {
        Cart cart = Cart.create("u001");
        assertThrows(DomainException.class, () -> cart.addItem(item("S1", "99.00", 100)));
    }

    @Test
    void 购物车总计金额计算正确() {
        Cart cart = Cart.create("u001");
        cart.addItem(item("S1", "99.00", 2));
        cart.addItem(item("S2", "2299.00", 1));
        assertEquals(Money.ofYuan("2497.00"), cart.totalAmount());
    }
}
