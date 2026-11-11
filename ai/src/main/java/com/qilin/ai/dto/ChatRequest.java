package com.qilin.ai.dto;

import lombok.Data;

@Data
public class ChatRequest {
    private Long conversationId;
    private String message;
    private Long productId;
}
