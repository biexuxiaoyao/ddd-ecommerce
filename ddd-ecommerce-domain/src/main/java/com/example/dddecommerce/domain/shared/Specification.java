package com.example.dddecommerce.domain.shared;

/**
 * 规约（Specification）模式：将一条业务规则封装为独立的谓词对象。
 *
 * DDD 要点：
 * 1. 复杂业务规则（"什么样的订单可以取消"）不应散落在 if-else 中，
 *    而应成为可命名、可测试、可组合的领域概念；
 * 2. 规约可通过 and/or/not 进行组合。
 */
public interface Specification<T> {

    boolean isSatisfiedBy(T candidate);

    default Specification<T> and(Specification<T> other) {
        return candidate -> this.isSatisfiedBy(candidate) && other.isSatisfiedBy(candidate);
    }

    default Specification<T> or(Specification<T> other) {
        return candidate -> this.isSatisfiedBy(candidate) || other.isSatisfiedBy(candidate);
    }

    default Specification<T> not() {
        return candidate -> !this.isSatisfiedBy(candidate);
    }
}
