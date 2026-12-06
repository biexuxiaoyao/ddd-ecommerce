package com.example.dddecommerce.domain.shared;

import java.util.Objects;

/**
 * 实体（Entity）基类。
 *
 * DDD 要点：
 * 1. 实体拥有唯一标识（ID），相等性只由【标识 + 类型】决定，而不是属性值；
 * 2. 实体具有生命周期，属性可变，但标识不变；
 * 3. 与值对象（按属性判等、不可变）形成鲜明对比。
 */
public abstract class Entity<ID> {

    /** 实体唯一标识。 */
    public abstract ID getId();

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Entity<?> other = (Entity<?>) o;
        ID id = getId();
        Object otherId = other.getId();
        // 未持久化（id 为空）的实体只与自身相等
        if (id == null || otherId == null) {
            return false;
        }
        return id.equals(otherId);
    }

    @Override
    public int hashCode() {
        ID id = getId();
        return id == null ? System.identityHashCode(this)
                : 31 * getClass().hashCode() + id.hashCode();
    }
}
