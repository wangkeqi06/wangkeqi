package com.qilin.order.service;

import com.qilin.common.constants.Constants.OrderStatusEnum;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrderStateMachineTest {

    @Test
    void allowsHappyPathAndRejectsSkippedOrRepeatedTransitions() {
        assertDoesNotThrow(() -> OrderStateMachine.requireTransition(
                OrderStatusEnum.WAIT_PAY, OrderStatusEnum.PAID));
        assertDoesNotThrow(() -> OrderStateMachine.requireTransition(
                OrderStatusEnum.PAID, OrderStatusEnum.SHIPPED));
        assertDoesNotThrow(() -> OrderStateMachine.requireTransition(
                OrderStatusEnum.SHIPPED, OrderStatusEnum.FINISHED));
        assertTrue(OrderStateMachine.canTransition(3, 5));
        assertFalse(OrderStateMachine.canTransition(0, 4));
        assertThrows(IllegalStateException.class, () -> OrderStateMachine.requireTransition(
                OrderStatusEnum.CANCELED, OrderStatusEnum.PAID));
        assertThrows(IllegalStateException.class, () -> OrderStateMachine.requireTransition(
                OrderStatusEnum.WAIT_PAY, OrderStatusEnum.FINISHED));
    }

    @Test
    void supportsAfterSaleAndRefundBranches() {
        assertTrue(OrderStateMachine.canTransition(1, 5));
        assertTrue(OrderStateMachine.canTransition(4, 5));
        assertTrue(OrderStateMachine.canTransition(3, 5));
        assertTrue(OrderStateMachine.canTransition(5, 6));
        assertTrue(OrderStateMachine.canTransition(6, 7));
        assertTrue(OrderStateMachine.canTransition(6, 9));
        assertTrue(OrderStateMachine.canTransition(9, 5));
        assertTrue(OrderStateMachine.canTransition(5, 8));
        assertTrue(OrderStateMachine.canTransition(8, 6));
        assertFalse(OrderStateMachine.canTransition(7, 1));
    }
}
