package com.example.orderview;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class OrderViewController {

    private final PaidOrderProjection projection;

    OrderViewController(PaidOrderProjection projection) {
        this.projection = projection;
    }

    @GetMapping("/api/paid-orders/{orderId}")
    ResponseEntity<PaidOrderProjection.View> get(@PathVariable String orderId) {
        return ResponseEntity.of(projection.find(orderId));
    }
}
