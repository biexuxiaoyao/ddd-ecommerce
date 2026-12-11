package com.example.dddecommerce.application.access;

import com.example.dddecommerce.domain.shared.DomainException;

public class CommerceAccessDenied extends DomainException {
    public CommerceAccessDenied() {
        super("无权访问此资源");
    }
}
