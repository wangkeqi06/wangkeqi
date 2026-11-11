package com.qilin.payment;

import com.qilin.common.config.JwtConfig;
import com.qilin.common.config.JwtProperties;
import com.qilin.common.config.RedisConfig;
import com.qilin.common.utils.TokenStore;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 基础模拟支付服务，端口 9003。
 */
@SpringBootApplication
@MapperScan("com.qilin.payment.dao")
@Import({RedisConfig.class, JwtProperties.class, JwtConfig.class, TokenStore.class})
@EnableScheduling
public class PaymentApp {
    public static void main(String[] args) {
        SpringApplication.run(PaymentApp.class, args);
    }
}
