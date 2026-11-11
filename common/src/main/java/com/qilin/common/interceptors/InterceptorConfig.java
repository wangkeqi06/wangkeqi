package com.qilin.common.interceptors;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 登录拦截器注册
 *
 * 拦所有业务请求，只放行登录、注册、支付回调和内部接口。
 *
 * 放行名单：
 *   /api/user/v1/register          注册
 *   /api/user/v1/login             登录
 *   /api/user/v1/email-code        获取验证码
 *   /api/user/v1/password/reset    邮箱验证码重置密码
 *   /api/user/v1/internal/**       服务间内部接口（靠 X-Internal-Token 自己鉴权）
 *   /api/order/v1/pay/notify      支付服务回调
 *   /api/payment/v1/**             支付中心（内部服务 + 收银台，单独鉴权）
 *   /error                         出错时的兜底页面
 */
@Configuration
public class InterceptorConfig implements WebMvcConfigurer {

    /**
     * 注册成 Bean，交给 Spring 管理（拦截器本身无状态，也可以直接 new）
     */
    @Bean
    public LoginInterceptor loginInterceptor() {
        return new LoginInterceptor();
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(loginInterceptor())
                .addPathPatterns("/**")
                .excludePathPatterns(
                        "/api/user/v1/register",
                        "/api/user/v1/login",
                        "/api/user/v1/email-code",
                        "/api/user/v1/captcha",
                        "/api/user/v1/password/reset",
                        "/api/user/v1/internal/**",
                        "/api/user/v1/address/internal/**",
                        "/api/product/v1/internal/**",
                        "/api/order/v1/internal/**",
                        "/api/order/v1/pay/notify/**",
                        "/api/payment/v1/**",
                        "/error"
                );
    }
}
