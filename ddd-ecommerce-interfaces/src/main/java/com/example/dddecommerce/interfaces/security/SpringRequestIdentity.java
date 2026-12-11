package com.example.dddecommerce.interfaces.security;

import com.example.dddecommerce.application.access.CommerceAccessDenied;
import com.example.dddecommerce.application.access.RequestIdentity;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
@Profile("access-control")
class SpringRequestIdentity implements RequestIdentity {

    @Override
    public String requireBuyer() {
        return requireRole("ROLE_BUYER");
    }

    @Override
    public String requireSeller() {
        return requireRole("ROLE_SELLER");
    }

    private String requireRole(String role) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()
                || auth.getAuthorities().stream().noneMatch(authority -> role.equals(authority.getAuthority()))) {
            throw new CommerceAccessDenied();
        }
        return auth.getName();
    }
}
