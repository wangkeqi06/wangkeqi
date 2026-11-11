package com.qilin.common.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * JWT 配置
 *
 * 密钥不再写死在代码里，而是放到 application.yml：
 *
 *   qilin:
 *     jwt:
 *       secret: 你的密钥（至少 32 个字符）
 *       expire-days: 7
 *       prefix: qilin
 *
 * 为什么要挪出来？因为源码一旦泄露（提交到公开仓库、反编译 jar），
 * 写死的密钥就等于把"伪造任意用户 token"的能力送出去了。
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "qilin.jwt")
public class JwtProperties {

    /** 签名密钥，由 config/.env 中的 JWT_SECRET 提供 */
    private String secret;

    /** token 有效期（天） */
    private long expireDays = 7;

    /** token 前缀，方便肉眼识别 */
    private String prefix = "qilin";
}
