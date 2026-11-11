package com.qilin.coupon;

import com.qilin.common.config.JwtConfig;
import com.qilin.common.config.JwtProperties;
import com.qilin.common.config.RedisConfig;
import com.qilin.common.interceptors.AdminInterceptorConfig;
import com.qilin.common.utils.TokenStore;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Import;

@EnableFeignClients
@SpringBootApplication
@Import({RedisConfig.class, JwtProperties.class, JwtConfig.class, TokenStore.class,
        AdminInterceptorConfig.class})
public class CouponApp {

    public static void main(String[] args) {
        SpringApplication.run(CouponApp.class, args);
    }
}
