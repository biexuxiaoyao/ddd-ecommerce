package com.example.dddecommerce.domain.order;

/**
 * 商品目录端口（Port）—— 订单上下文对商品上下文的依赖声明。
 *
 * DDD 要点（防腐层 + 依赖倒置）：
 * 订单上下文只认识这个接口与 ProductSnapshot 快照模型，
 * 真正访问商品上下文/商品微服务的适配器位于基础设施层（ACL），
 * 商品上下文的模型变化不会"腐蚀"订单领域。
 */
public interface ProductCatalogPort {

    /**
     * 获取在售商品/SKU 的快照。
     * 商品下架、SKU 不存在等情况由实现方以领域异常表达。
     */
    ProductSnapshot getSnapshot(String productId, String skuId);
}
