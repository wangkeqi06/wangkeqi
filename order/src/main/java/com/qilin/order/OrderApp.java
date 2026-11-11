package com.qilin.order;

import com.qilin.common.config.JwtConfig;
import com.qilin.common.config.JwtProperties;
import com.qilin.common.config.RedisConfig;
import com.qilin.common.utils.TokenStore;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 订单服务启动类
 *
 * 只扫订单自己的包 + common 的拦截器（订单接口全部要登录），
 * Redis/JWT 配置单独导入；不扫 MinIO / 缓存这些用不上的配置。
 */
@SpringBootApplication
@ComponentScan(basePackages = {"com.qilin.order", "com.qilin.common.interceptors"})
@Import({RedisConfig.class, JwtProperties.class, JwtConfig.class, TokenStore.class})
@EnableFeignClients
@EnableScheduling
@MapperScan("com.qilin.order.dao")
public class OrderApp {
    public static void main(String[] args) {
        SpringApplication.run(OrderApp.class, args);
    }
}
