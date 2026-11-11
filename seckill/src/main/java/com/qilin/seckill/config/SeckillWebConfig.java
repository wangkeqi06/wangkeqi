package com.qilin.seckill.config;

import com.qilin.common.interceptors.LoginInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class SeckillWebConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new LoginInterceptor())
                .addPathPatterns("/api/seckill/v1/**")
                .excludePathPatterns(
                        "/api/seckill/v1/activities",
                        "/api/seckill/v1/activities/*",
                        "/api/seckill/v1/internal/**");
    }
}
