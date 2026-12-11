package com.example.dddecommerce.application.cart;

import com.example.dddecommerce.application.access.CommerceAccess;
import com.example.dddecommerce.application.cart.dto.CartDTO;
import com.example.dddecommerce.domain.cart.Cart;
import com.example.dddecommerce.domain.cart.CartRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 购物车查询服务（CQRS 查询侧）。 */
@Service
@RequiredArgsConstructor
public class CartQueryService {

    private final CartRepository cartRepository;
    private final CommerceAccess access;

    @Transactional(readOnly = true)
    public CartDTO getCart(String customerId) {
        access.requireBuyer(customerId);
        return cartRepository.findByCustomerId(customerId)
                .map(CartDTO::from)
                .orElse(new CartDTO(customerId, List.of(), "¥0.00"));
    }
}
