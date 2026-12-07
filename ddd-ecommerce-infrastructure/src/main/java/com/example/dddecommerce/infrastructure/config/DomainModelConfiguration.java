package com.example.dddecommerce.infrastructure.config;

import com.example.dddecommerce.domain.catalog.ProductFactory;
import com.example.dddecommerce.domain.inventory.InventoryDomainService;
import com.example.dddecommerce.domain.inventory.InventoryRepository;
import com.example.dddecommerce.domain.order.OrderCancellationPolicy;
import com.example.dddecommerce.domain.order.OrderDomainService;
import com.example.dddecommerce.domain.order.OrderFactory;
import com.example.dddecommerce.domain.order.OrderRepository;
import com.example.dddecommerce.domain.payment.PaymentFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * 领域对象装配配置。
 *
 * DDD 要点：领域层保持纯净（不出现任何 Spring 注解），
 * 领域服务/工厂由基础设施层的配置类装配进 Spring 容器——
 * 这让领域模型可以完全脱离容器进行单元测试。
 */
@Configuration
public class DomainModelConfiguration {

    @Bean
    public OrderFactory orderFactory() {
        return new OrderFactory();
    }

    @Bean
    public OrderCancellationPolicy orderCancellationPolicy() {
        return new OrderCancellationPolicy(Clock.systemDefaultZone());
    }

    @Bean
    public OrderDomainService orderDomainService(OrderRepository orderRepository,
                                                 OrderCancellationPolicy cancellationPolicy) {
        return new OrderDomainService(orderRepository, cancellationPolicy);
    }

    @Bean
    public InventoryDomainService inventoryDomainService(InventoryRepository inventoryRepository) {
        return new InventoryDomainService(inventoryRepository);
    }

    @Bean
    public ProductFactory productFactory() {
        return new ProductFactory();
    }

    @Bean
    public Clock paymentClock() {
        return Clock.systemUTC();
    }

    @Bean
    public PaymentFactory paymentFactory() {
        return new PaymentFactory();
    }
}
