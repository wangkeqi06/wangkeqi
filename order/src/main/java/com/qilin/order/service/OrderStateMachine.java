package com.qilin.order.service;

import com.qilin.common.constants.Constants.OrderStatusEnum;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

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

    /** 数字状态码 -> 枚举，避免每次都线性遍历 values() */
    private static final Map<Integer, OrderStatusEnum> BY_INDEX = Arrays.stream(OrderStatusEnum.values())
            .collect(Collectors.toMap(OrderStatusEnum::getIndex, status -> status));

    public static void requireTransition(OrderStatusEnum from, OrderStatusEnum to) {
        if (from == null || to == null || !TRANSITIONS.getOrDefault(from, Set.of()).contains(to)) {
            throw new IllegalStateException("不允许的订单状态转换: " + from + " -> " + to);
        }
    }

    public static boolean canTransition(int from, int to) {
        OrderStatusEnum source = from(from);
        OrderStatusEnum target = from(to);
        if (source == null || target == null) {
            return false;
        }
        return TRANSITIONS.getOrDefault(source, Set.of()).contains(target);
    }

    private static OrderStatusEnum from(int value) {
        return BY_INDEX.get(value);
    }
}
