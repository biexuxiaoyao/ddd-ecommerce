package com.example.dddecommerce.domain.shared.model;

import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 收货地址值对象：整体有意义、不可变、按属性判等。
 * 作为共享内核被订单等多个上下文复用（上下文映射中的 Shared Kernel 模式）。
 */
public record Address(String province, String city, String district, String detail) {

    public Address {
        Objects.requireNonNull(province, "省份不能为空");
        Objects.requireNonNull(city, "城市不能为空");
        Objects.requireNonNull(district, "区县不能为空");
        Objects.requireNonNull(detail, "详细地址不能为空");
    }

    public String fullAddress() {
        return Stream.of(province, city, district, detail)
                .collect(Collectors.joining(" "));
    }
}
