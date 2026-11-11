package com.qilin.common.config;

import com.qilin.common.utils.JWTUtil;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;

/**
 * 把 yml 里的 JWT 配置注入到静态工具类 JWTUtil 里
 *
 * 为什么这么绕？因为 JWTUtil 是 static 工具类（拦截器里直接调用，不需要注入），
 * 而 Spring 的 @Value 只能注入到 Bean 的实例字段上。
 * 折中办法：启动时用一个 Bean 把配置"推"进静态字段。
 */
@Slf4j
@Configuration
public class JwtConfig {

    @Autowired
    private JwtProperties jwtProperties;

    @PostConstruct
    public void init() {
        JWTUtil.configure(jwtProperties.getSecret(),
                jwtProperties.getExpireDays() * 24L * 60 * 60 * 1000,
                jwtProperties.getPrefix());
        log.info("JWT 配置已加载：有效期 {} 天", jwtProperties.getExpireDays());
    }
}
