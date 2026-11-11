package com.qilin.seckill.config;

import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;

public class InternalFeignConfig {

    @Bean
    public RequestInterceptor internalTokenInterceptor(
            @Value("${qilin.internal.token}") String internalToken) {
        return template -> template.header("X-Internal-Token", internalToken);
    }
}
