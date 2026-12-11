package com.example.dddecommerce.interfaces.web;

import com.example.dddecommerce.application.order.CancelOrderCommand;
import com.example.dddecommerce.application.order.OrderApplicationService;
import com.example.dddecommerce.application.order.OrderQueryService;
import com.example.dddecommerce.application.order.PlaceOrderCommand;
import com.example.dddecommerce.application.order.dto.OrderDetailDTO;
import com.example.dddecommerce.application.order.dto.OrderSummaryDTO;
import com.example.dddecommerce.application.order.dto.RefundProgressDTO;
import com.example.dddecommerce.application.protection.TradeAdmission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 订单 REST 接口（用户接口层）。
 *
 * DDD 要点：控制器只做【协议适配】——解析请求、调用应用服务、包装响应；
 * 不出现任何业务规则。一个 Controller 对应一个限界上下文的对外入口。
 */
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderApplicationService orderApplicationService;
    private final OrderQueryService orderQueryService;

    /** 下单。 */
    @TradeLimited(TradeAdmission.Route.CHECKOUT)
    @PostMapping
    public ApiResponse<String> placeOrder(@RequestBody PlaceOrderCommand command,
                                          @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        return ApiResponse.ok(orderApplicationService.placeOrder(command, key));
    }

    /** 取消订单。 */
    @PostMapping("/{orderId}/cancel")
    public ApiResponse<Void> cancelOrder(@PathVariable String orderId,
                                         @RequestBody CancelOrderCommand command) {
        orderApplicationService.cancelOrder(orderId, command.reason());
        return ApiResponse.ok(null);
    }

    /** 商家发货。 */
    @PostMapping("/{orderId}/ship")
    public ApiResponse<Void> shipOrder(@PathVariable String orderId) {
        orderApplicationService.shipOrder(orderId);
        return ApiResponse.ok(null);
    }

    /** 买家确认收货。 */
    @PostMapping("/{orderId}/confirm")
    public ApiResponse<Void> confirmReceipt(@PathVariable String orderId) {
        orderApplicationService.confirmReceipt(orderId);
        return ApiResponse.ok(null);
    }

    /** 订单详情。 */
    @GetMapping("/{orderId}")
    public ApiResponse<OrderDetailDTO> getOrder(@PathVariable String orderId) {
        return ApiResponse.ok(orderQueryService.getOrder(orderId));
    }

    @GetMapping("/{orderId}/refund")
    public ApiResponse<RefundProgressDTO> getRefundProgress(@PathVariable String orderId) {
        return ApiResponse.ok(orderQueryService.getRefundProgress(orderId));
    }

    /** 买家订单列表。 */
    @GetMapping("/customers/{customerId}")
    public ApiResponse<List<OrderSummaryDTO>> listCustomerOrders(@PathVariable String customerId) {
        return ApiResponse.ok(orderQueryService.listCustomerOrders(customerId));
    }
}
