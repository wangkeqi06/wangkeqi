package com.qilin.coupon;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CouponModuleSmokeTest {

    @Test
    void moduleHasExpectedIdentity() {
        assertEquals("coupon", CouponApp.class.getPackageName().substring("com.qilin.".length()));
    }
}
