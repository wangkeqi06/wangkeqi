package com.qilin.ai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AiModuleSmokeTest {

    @Test
    void moduleHasExpectedIdentity() {
        assertEquals("ai", AiApp.class.getPackageName().substring("com.qilin.".length()));
    }
}
