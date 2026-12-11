package com.example.dddecommerce.domain.shared.model;

import com.example.dddecommerce.domain.shared.DomainException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 值对象单元测试——纯领域测试，不需要 Spring 容器。
 * （领域层不依赖任何框架，是可测试性的根基）
 */
class MoneyTest {

    @Test
    void 值对象按属性值判等_与标度无关() {
        assertEquals(Money.ofYuan("10.00"), Money.ofYuan("10.0"));
        assertEquals(Money.ofYuan("10.00").hashCode(), Money.ofYuan("10.0").hashCode());
    }

    @Test
    void 加法与乘法() {
        assertEquals(Money.ofYuan("6098.00"), Money.ofYuan("5999.00").add(Money.ofYuan("99.00")));
        assertEquals(Money.ofYuan("297.00"), Money.ofYuan("99.00").multiply(3));
    }

    @Test
    void 不允许负金额() {
        assertThrows(DomainException.class, () -> Money.ofYuan("-1"));
    }

    @Test
    void 运算返回新实例_保证不可变性() {
        Money ten = Money.ofYuan("10.00");
        Money twenty = ten.add(ten);
        assertEquals(Money.ofYuan("10.00"), ten);
        assertTrue(twenty.isGreaterThan(ten));
    }

    @Test
    void 按币种最小单位无损转换_拒绝隐式舍入和混币种运算() {
        var yen = Money.fromMinorUnits(1234, "JPY");
        var dinar = Money.fromMinorUnits(1234, "KWD");
        assertEquals(new BigDecimal("1234"), yen.amount());
        assertEquals(new BigDecimal("1.234"), dinar.amount());
        assertEquals(1234, dinar.minorUnits());
        assertEquals(1234, Money.ofYuan("12.34").minorUnits());
        assertThrows(DomainException.class, () -> Money.of(new BigDecimal("1.01"), "JPY"));
        assertThrows(DomainException.class, () -> Money.of(new BigDecimal("1.2345"), "KWD"));
        assertThrows(DomainException.class, () -> yen.add(dinar));
        assertThrows(DomainException.class, () -> yen.isGreaterThan(dinar));
    }
}
