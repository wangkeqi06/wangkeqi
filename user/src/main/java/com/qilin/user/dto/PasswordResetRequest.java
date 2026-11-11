package com.qilin.user.dto;

import lombok.Data;

@Data
public class PasswordResetRequest {
    private String mail;
    private String code;
    private String newPassword;
}
