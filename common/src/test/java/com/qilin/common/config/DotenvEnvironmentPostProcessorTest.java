package com.qilin.common.config;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DotenvEnvironmentPostProcessorTest {

    @Test
    void parsesCommentsExportsQuotesAndEmptyValues() {
        Map<String, String> values = DotenvEnvironmentPostProcessor.parse(List.of(
                "# comment",
                "MYSQL_HOST=192.168.160.128",
                "export REDIS_USERNAME=",
                "JWT_SECRET=\"secret-value\"",
                "IGNORED_LINE"
        ));

        assertEquals("192.168.160.128", values.get("MYSQL_HOST"));
        assertEquals("", values.get("REDIS_USERNAME"));
        assertEquals("secret-value", values.get("JWT_SECRET"));
        assertEquals(3, values.size());
    }
}
