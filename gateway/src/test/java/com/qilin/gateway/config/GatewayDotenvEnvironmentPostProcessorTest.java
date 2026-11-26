package com.qilin.gateway.config;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GatewayDotenvEnvironmentPostProcessorTest {

    @Test
    void parsesGatewayEnvironmentValues() {
        Map<String, String> values = GatewayDotenvEnvironmentPostProcessor.parse(List.of(
                "# gateway",
                "JWT_SECRET=\"local-secret\"",
                "SHOP_IP=127.0.0.1"
        ));

        assertEquals("local-secret", values.get("JWT_SECRET"));
        assertEquals("127.0.0.1", values.get("SHOP_IP"));
    }
}
