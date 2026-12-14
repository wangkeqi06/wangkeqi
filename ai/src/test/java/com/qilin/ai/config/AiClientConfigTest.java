package com.qilin.ai.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AiClientConfigTest {

    @Test
    void acceptsLocalAndRemoteOllamaEndpoints() {
        // 本机开发走回环地址；服务部署在虚拟机时走 Windows 宿主机网卡地址
        assertDoesNotThrow(() -> AiClientConfig.validateBaseUrl("http://127.0.0.1:11434"));
        assertDoesNotThrow(() -> AiClientConfig.validateBaseUrl("http://localhost:11434"));
        assertDoesNotThrow(() -> AiClientConfig.validateBaseUrl("http://192.168.160.1:11434"));
    }

    @Test
    void rejectsBlankOrInvalidScheme() {
        assertThrows(IllegalStateException.class,
                () -> AiClientConfig.validateBaseUrl(""));
        assertThrows(IllegalStateException.class,
                () -> AiClientConfig.validateBaseUrl("127.0.0.1:11434"));
    }
}
