package com.qilin.user.dto;

import lombok.Data;

@Data
public class AdminRoleRequest {
    private Long userId;
    private Integer role;
    private String reason;
}
