package com.qilin.ai.config;

import io.micrometer.observation.ObservationRegistry;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaOptions;
import org.springframework.ai.ollama.management.ModelManagementOptions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.retry.support.RetryTemplate;

import java.util.Locale;

@Configuration
public class AiClientConfig {

    @Bean
    public ChatClient qilinAiChatClient(AiProperties properties) {
        validateBaseUrl(properties.getBaseUrl());
        OllamaApi api = OllamaApi.builder()
                .baseUrl(properties.getBaseUrl())
                .build();
        OllamaOptions options = OllamaOptions.builder()
                .model(properties.getChatModel())
                .temperature(0.25)
                .numPredict(properties.getMaxOutputTokens())
                .build();
        OllamaChatModel model = OllamaChatModel.builder()
                .ollamaApi(api)
                .defaultOptions(options)
                .toolCallingManager(DefaultToolCallingManager.builder()
                        .observationRegistry(ObservationRegistry.NOOP)
                        .build())
                .modelManagementOptions(ModelManagementOptions.defaults())
                .retryTemplate(new RetryTemplate())
                .build();
        return ChatClient.builder(model).build();
    }

    static void validateBaseUrl(String baseUrl) {
        String value = baseUrl == null ? "" : baseUrl.trim().toLowerCase(Locale.ROOT);
        if (value.isBlank()) {
            throw new IllegalStateException(
                    "AI_BASE_URL 未配置，请填写 Ollama 地址，例如 http://127.0.0.1:11434");
        }
        if (!value.startsWith("http://") && !value.startsWith("https://")) {
            throw new IllegalStateException(
                    "AI_BASE_URL 必须以 http:// 或 https:// 开头，当前值：" + baseUrl);
        }
    }
}
