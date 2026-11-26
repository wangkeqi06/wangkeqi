package com.qilin.order.service;

import com.qilin.common.constants.Constants.OrderStatusEnum;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public final class OrderStateMachine {

    private static final Map<OrderStatusEnum, Set<OrderStatusEnum>> TRANSITIONS = Map.of(
            OrderStatusEnum.WAIT_PAY, EnumSet.of(OrderStatusEnum.PAID, OrderStatusEnum.CANCELED),
            OrderStatusEnum.PAID, EnumSet.of(OrderStatusEnum.SHIPPED, OrderStatusEnum.AFTER_SALE),
            OrderStatusEnum.SHIPPED, EnumSet.of(OrderStatusEnum.FINISHED, OrderStatusEnum.AFTER_SALE),
            OrderStatusEnum.FINISHED, EnumSet.of(OrderStatusEnum.AFTER_SALE),
            OrderStatusEnum.AFTER_SALE, EnumSet.of(OrderStatusEnum.REFUNDING, OrderStatusEnum.PAID,
                    OrderStatusEnum.SHIPPED, OrderStatusEnum.FINISHED, OrderStatusEnum.RETURNING),
            OrderStatusEnum.RETURNING, EnumSet.of(OrderStatusEnum.REFUNDING),
            OrderStatusEnum.REFUNDING, EnumSet.of(OrderStatusEnum.REFUNDED,
                    OrderStatusEnum.PARTIALLY_REFUNDED),
            OrderStatusEnum.REFUNDED, EnumSet.noneOf(OrderStatusEnum.class),
            OrderStatusEnum.PARTIALLY_REFUNDED, EnumSet.of(OrderStatusEnum.AFTER_SALE),
            OrderStatusEnum.CANCELED, EnumSet.noneOf(OrderStatusEnum.class)
    );

    private OrderStateMachine() {
    }

    public static void requireTransition(OrderStatusEnum from, OrderStatusEnum to) {
        if (from == null || to == null || !TRANSITIONS.getOrDefault(from, Set.of()).contains(to)) {
            throw new IllegalStateException("不允许的订单状态转换: " + from + " -> " + to);
        }
    }

    public static boolean canTransition(int from, int to) {
        return TRANSITIONS.getOrDefault(from(from), Set.of()).contains(from(to));
    }

    private static OrderStatusEnum from(int value) {
        for (OrderStatusEnum status : OrderStatusEnum.values()) {
            if (status.getIndex() == value) {
                return status;
            }
        }
        return null;
    }
}
