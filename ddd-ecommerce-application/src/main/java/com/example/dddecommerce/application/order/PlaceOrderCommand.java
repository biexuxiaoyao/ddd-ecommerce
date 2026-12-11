package com.example.dddecommerce.application.order;

import java.util.List;

/**
 * 下单命令（Command）—— CQRS 命令侧的输入模型。
 * 命令描述"用户想让系统做什么"，只携带必要数据；
 * 价格等敏感数据不在命令中，由应用层经防腐层从商品上下文获取，防止客户端篡改。
 */
public record PlaceOrderCommand(String customerId, String province, String city,
                                String district, String detail, List<OrderItemCommand> items) {

    /**
     * 命令是不可变的输入快照。
     * 拷贝一份，避免调用方在下单编排过程中改动条目列表，
     * 导致"幂等指纹"与"实际下单内容"不一致。
     */
    public PlaceOrderCommand {
        items = items == null ? null : List.copyOf(items);
    }
}
