package com.qilin.user.dto;

import lombok.Data;

@Data
public class EmailCodeRequest {
    private String mail;
    private String scene;
    private String captchaCode;
}
