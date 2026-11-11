package com.qilin.user.dto;

import lombok.Data;

@Data
public class ProfileUpdateRequest {
    private String name;
    private String slogan;
    private Integer sex;
}
