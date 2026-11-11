package com.qilin.order.config;

import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;

/**
 * 内部调用令牌（只给"服务间内部接口"用）
 *
 * 秒杀下单时 order 要问 user 服务"这个用户的默认地址"，
 * 这个接口不接受用户 token（因为调用方是服务，不是用户），
 * 而是认一个内部令牌 X-Internal-Token。
 *
 * 注意：这个类**故意不加 @Configuration**。
 * 加了的话它会被组件扫描当成全局配置，给所有 Feign 客户端都加这个头；
 * 不加则只在 @FeignClient(configuration = InternalFeignConfig.class) 里生效，
 * 作用域正好是"需要它的那一个客户端"。
 */
public class InternalFeignConfig {

    @Value("${qilin.internal.token}")
    private String internalToken;

    @Bean
    public RequestInterceptor internalTokenInterceptor() {
        return template -> template.header("X-Internal-Token", internalToken);
    }
}
