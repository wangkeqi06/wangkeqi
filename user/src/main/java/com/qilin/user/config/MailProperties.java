package com.qilin.user.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "qilin.mail")
public class MailProperties {

    private String host = "smtp.qq.com";
    private int port = 465;
    private String username;
    private String password;
    private boolean mock;
    private boolean requireVerification = true;
}
