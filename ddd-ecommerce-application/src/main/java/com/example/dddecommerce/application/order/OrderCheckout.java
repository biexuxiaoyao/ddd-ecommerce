package com.example.dddecommerce.application.order;

import com.example.dddecommerce.application.access.CommerceAccess;
import com.example.dddecommerce.domain.order.Order;
import com.example.dddecommerce.domain.order.OrderDomainService;
import com.example.dddecommerce.domain.order.OrderFactory;
import com.example.dddecommerce.domain.order.OrderItemData;
import com.example.dddecommerce.domain.order.OrderRepository;
import com.example.dddecommerce.domain.order.ProductCatalogPort;
import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.event.DomainEventPublisher;
import com.example.dddecommerce.domain.shared.model.Address;
import com.example.dddecommerce.domain.shared.model.Quantity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
class OrderCheckout {

    private final CheckoutStore checkoutStore;
    private final OrderRepository orderRepository;
    private final OrderFactory orderFactory;
    private final OrderDomainService orderDomainService;
    private final ProductCatalogPort productCatalogPort;
    private final DomainEventPublisher domainEventPublisher;
    private final CommerceAccess access;

    record Result(String orderId, boolean replayed) {
    }

    @Transactional
    public Result place(PlaceOrderCommand command, String key) {
        if (key != null && (key.isBlank() || key.length() > 128)) {
            throw new DomainException("Idempotency-Key 必须为 1 到 128 个字符");
        }
        checkoutStore.lockBuyer(command.customerId());
        if (key == null) {
            return new Result(createOrder(command), false);
        }

        String fingerprint = fingerprint(command);
        var previous = checkoutStore.findReceipt(command.customerId(), key);
        if (previous.isPresent()) {
            var receipt = previous.get();
            if (!receipt.fingerprint().equals(fingerprint)) {
                throw new CheckoutConflictException();
            }
            return new Result(receipt.orderId(), true);
        }
        String orderId = createOrder(command);
        checkoutStore.saveReceipt(command.customerId(), key, new CheckoutStore.Receipt(fingerprint, orderId));
        return new Result(orderId, false);
    }

    private String createOrder(PlaceOrderCommand command) {
        orderDomainService.assertCustomerCanPlaceOrder(command.customerId());
        var itemData = new ArrayList<OrderItemData>();
        var sellers = new HashSet<String>();
        for (var item : command.items()) {
            var snapshot = productCatalogPort.getSnapshot(item.productId(), item.skuId());
            sellers.add(snapshot.sellerId());
            itemData.add(new OrderItemData(snapshot.productId(), snapshot.skuId(),
                    snapshot.productName(), snapshot.price(), new Quantity(item.quantity())));
        }
        String sellerId = sellers.size() == 1 ? sellers.iterator().next() : null;
        if (access.enabled() && sellerId == null && !itemData.isEmpty()) {
            throw new DomainException("订单商品必须归属同一商家，请分开下单");
        }
        var address = new Address(command.province(), command.city(), command.district(), command.detail());
        Order order = orderFactory.create(command.customerId(), sellerId, address, itemData);
        orderRepository.save(order);
        domainEventPublisher.publishAll(order.pullDomainEvents());
        return order.getId().value();
    }

    private String fingerprint(PlaceOrderCommand command) {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("缺少 SHA-256", e);
        }
        hashField(digest, command.province());
        hashField(digest, command.city());
        hashField(digest, command.district());
        hashField(digest, command.detail());
        for (OrderItemCommand item : command.items()) {
            hashField(digest, item.productId());
            hashField(digest, item.skuId());
            hashField(digest, Integer.toString(item.quantity()));
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private void hashField(MessageDigest digest, String field) {
        if (field == null) {
            digest.update("-1:".getBytes(StandardCharsets.UTF_8));
            return;
        }
        byte[] bytes = field.getBytes(StandardCharsets.UTF_8);
        digest.update((bytes.length + ":").getBytes(StandardCharsets.UTF_8));
        digest.update(bytes);
    }
}
