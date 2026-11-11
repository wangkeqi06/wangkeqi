package com.qilin.common.interceptors;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 管理员权限拦截器注册
 *
 * 拦所有路径，但只有被 @AdminOnly 标注的接口才会真正校验权限，
 * 其它接口直接放行（AdminInterceptor 内部判断）。
 *
 * 这样一个配置类就能同时服务四个服务：
 *   - user/order 通过包扫描加载
 *   - product/coupon 通过 @Import 显式引入
 */
@Configuration
public class AdminInterceptorConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AdminInterceptor()).addPathPatterns("/**");
    }
}
