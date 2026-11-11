package com.qilin.seckill;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class SeckillModuleSmokeTest {

    @Test
    void moduleHasExpectedIdentity() {
        assertTrue(SeckillApp.class.getPackageName().endsWith(".seckill"));
    }
}
