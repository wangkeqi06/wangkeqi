package com.qilin.user.dto;

import lombok.Data;

@Data
public class AdminStatusRequest {
    private Long userId;
    private Integer status;
    private String reason;
}
