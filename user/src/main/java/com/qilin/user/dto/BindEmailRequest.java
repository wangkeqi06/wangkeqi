package com.qilin.user.dto;

import lombok.Data;

@Data
public class BindEmailRequest {
    private String mail;
    private String code;
    private String password;
}
