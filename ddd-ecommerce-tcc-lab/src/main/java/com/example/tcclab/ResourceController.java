package com.example.tcclab;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/internal/tcc")
@Profile("(inventory & !wallet & !coordinator) | (wallet & !inventory & !coordinator)")
class ResourceController {

    private final ResourceBranch branch;

    ResourceController(ResourceBranch branch) {
        this.branch = branch;
    }

    @PutMapping("/{id}/try")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reserve(@PathVariable UUID id, @RequestBody Amount request) {
        branch.reserve(id, request.amount());
    }

    @PutMapping("/{id}/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void confirm(@PathVariable UUID id, @RequestBody Amount request) {
        branch.confirm(id, request.amount());
    }

    @PutMapping("/{id}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(@PathVariable UUID id, @RequestBody Amount request) {
        branch.cancel(id, request.amount());
    }

    @GetMapping("/resource")
    ResourceBranch.View get() {
        return branch.resource();
    }

    record Amount(long amount) {
    }
}
