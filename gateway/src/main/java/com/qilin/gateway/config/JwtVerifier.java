package com.qilin.gateway.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.Data;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * 网关的 JWT 校验
 *
 * 为什么不复用 common 里的 JWTUtil？
 * 因为 common 依赖 spring-boot-starter-web（Spring MVC），
 * 而网关是 WebFlux 的，引入 MVC 会导致网关启动失败。
 * 所以这里只把"验签"这几行复制过来，密钥仍然从同一份配置读（qilin.jwt.secret），
 * 保证和 user 服务签发的 token 对得上。
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "qilin.jwt")
public class JwtVerifier {

    private static final Logger log = LoggerFactory.getLogger(JwtVerifier.class);

    /** 和 user 服务完全一致的密钥 */
    private String secret;

    /** token 前缀 */
    private String prefix = "qilin";

    @PostConstruct
    void validateSecret() {
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException("JWT_SECRET must contain at least 32 characters");
        }
    }

    /**
     * 校验并解析 token
     *
     * @return 解析成功返回 Claims，失败返回 null（过期/篡改/格式错）
     */
    public Claims parse(String token) {
        if (token == null || token.isEmpty()) {
            return null;
        }
        try {
            SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
            String real = token.startsWith(prefix) ? token.substring(prefix.length()) : token;
            return Jwts.parser().verifyWith(key).build().parseSignedClaims(real).getPayload();
        } catch (Exception e) {
            log.debug("网关解析 token 失败: {}", e.getMessage());
            return null;
        }
    }
}
