package com.qilin.ai.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AiClientConfigTest {

    @Test
    void rejectsLocalAndLinuxOllamaEndpoints() {
        assertDoesNotThrow(() -> AiClientConfig.validateBaseUrl("http://192.168.160.1:11434"));
        assertThrows(IllegalStateException.class,
                () -> AiClientConfig.validateBaseUrl("http://localhost:11434"));
        assertThrows(IllegalStateException.class,
                () -> AiClientConfig.validateBaseUrl("http://192.168.160.128:11434"));
    }
}
