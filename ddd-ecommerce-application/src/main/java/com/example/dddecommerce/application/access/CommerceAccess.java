package com.example.dddecommerce.application.access;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class CommerceAccess {

    private final Optional<RequestIdentity> identity;

    public boolean enabled() {
        return identity.isPresent();
    }

    public void requireBuyer(String customerId) {
        identity.ifPresent(auth -> checkOwner(auth.requireBuyer(), customerId));
    }

    public void requireSeller(String sellerId) {
        identity.ifPresent(auth -> checkOwner(auth.requireSeller(), sellerId));
    }

    public String sellerOr(String fallback) {
        return identity.map(RequestIdentity::requireSeller).orElse(fallback);
    }

    private void checkOwner(String actor, String owner) {
        if (!actor.equals(owner)) {
            throw new CommerceAccessDenied();
        }
    }
}
