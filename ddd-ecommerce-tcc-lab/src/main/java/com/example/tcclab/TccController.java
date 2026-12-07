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
@RequestMapping("/api/tcc/transactions")
@Profile("coordinator & !inventory & !wallet")
class TccController {

    private final TccTransactions transactions;

    TccController(TccTransactions transactions) {
        this.transactions = transactions;
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.ACCEPTED)
    TccTransactions.Transaction start(@PathVariable UUID id, @RequestBody Purchase purchase) {
        return transactions.create(id, purchase.stock(), purchase.walletCents());
    }

    @GetMapping("/{id}")
    TccTransactions.Transaction get(@PathVariable UUID id) {
        return transactions.get(id);
    }

    record Purchase(long stock, long walletCents) {
    }
}
