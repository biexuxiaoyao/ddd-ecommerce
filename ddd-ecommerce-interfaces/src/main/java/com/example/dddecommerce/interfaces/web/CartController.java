package com.example.dddecommerce.interfaces.web;

import com.example.dddecommerce.application.cart.AddCartItemCommand;
import com.example.dddecommerce.application.cart.CartApplicationService;
import com.example.dddecommerce.application.cart.CartQueryService;
import com.example.dddecommerce.application.cart.UpdateCartItemCommand;
import com.example.dddecommerce.application.cart.dto.CartDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 购物车接口（购物车上下文的对外入口）。 */
@RestController
@RequestMapping("/api/carts")
@RequiredArgsConstructor
public class CartController {

    private final CartApplicationService cartApplicationService;
    private final CartQueryService cartQueryService;

    /** 加入购物车。 */
    @PostMapping("/items")
    public ApiResponse<Void> addItem(@RequestBody AddCartItemCommand command) {
        cartApplicationService.addItem(command);
        return ApiResponse.ok(null);
    }

    /** 修改条目数量。 */
    @PutMapping("/items")
    public ApiResponse<Void> changeQuantity(@RequestBody UpdateCartItemCommand command) {
        cartApplicationService.changeQuantity(command);
        return ApiResponse.ok(null);
    }

    /** 移除条目。 */
    @DeleteMapping("/items")
    public ApiResponse<Void> removeItem(@RequestParam String customerId, @RequestParam String skuId) {
        cartApplicationService.removeItem(customerId, skuId);
        return ApiResponse.ok(null);
    }

    /** 清空购物车。 */
    @DeleteMapping
    public ApiResponse<Void> clear(@RequestParam String customerId) {
        cartApplicationService.clear(customerId);
        return ApiResponse.ok(null);
    }

    /** 查看购物车。 */
    @GetMapping("/{customerId}")
    public ApiResponse<CartDTO> getCart(@PathVariable String customerId) {
        return ApiResponse.ok(cartQueryService.getCart(customerId));
    }
}
