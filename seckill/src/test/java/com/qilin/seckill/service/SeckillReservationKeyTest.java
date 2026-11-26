package com.qilin.seckill.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class SeckillReservationKeyTest {

    @Test
    void purchaseLimitIsScopedToActivityAndUser() {
        String firstUser = SeckillService.userKey(42L, 1001L);
        String secondUser = SeckillService.userKey(42L, 1002L);
        String anotherActivity = SeckillService.userKey(43L, 1001L);

        assertEquals("qilinmall:seckill:users:42:1001", firstUser);
        assertNotEquals(firstUser, secondUser);
        assertNotEquals(firstUser, anotherActivity);
    }
}
