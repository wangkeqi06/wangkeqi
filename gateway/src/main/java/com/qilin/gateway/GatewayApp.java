package com.qilin.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 网关（端口 8080）—— 整个系统的唯一入口
 *
 * 它做四件事：
 *   1. **路由**：/api/user/** 转给 user 服务，/api/product/** 转给 product 服务…
 *   2. **鉴权**：统一校验 JWT，非法请求直接挡在门外（不用每个服务重复写）
 *   3. **身份透传**：把 token 里的 userId/role 放进请求头，下游服务直接用
 *   4. **静态页面**：直接托管商城前端。
 */
@SpringBootApplication
public class GatewayApp {
    public static void main(String[] args) {
        SpringApplication.run(GatewayApp.class, args);
    }
}
