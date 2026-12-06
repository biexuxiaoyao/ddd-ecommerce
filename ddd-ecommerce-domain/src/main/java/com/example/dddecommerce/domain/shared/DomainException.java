package com.example.dddecommerce.domain.shared;

/**
 * 领域异常基类：表达业务规则被违反。
 * 领域层只抛出语义化的业务异常，不关心 HTTP 状态码（那是接口层的事）。
 */
public class DomainException extends RuntimeException {

    public DomainException(String message) {
        super(message);
    }

    public DomainException(String message, Throwable cause) {
        super(message, cause);
    }
}
