package com.qilin.ai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "qilin.ai")
public class AiProperties {
    private String provider = "ollama";
    private String baseUrl = "http://192.168.160.1:11434";
    private String apiKey;
    private String chatModel = "qwen2.5:0.5b";
    private String embeddingModel = "nomic-embed-text";
    private Integer maxOutputTokens = 800;
    private Integer timeoutSeconds = 60;
}
