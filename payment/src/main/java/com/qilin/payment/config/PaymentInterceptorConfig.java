package com.qilin.payment.config;

import com.qilin.common.interceptors.LoginInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Payment details and mock confirmation require a logged-in owner.
 * Internal payment calls stay outside this gate and are protected by the internal token.
 */
@Configuration
public class PaymentInterceptorConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new LoginInterceptor())
                .addPathPatterns("/api/payment/v1/**")
                .excludePathPatterns(
                        "/api/payment/v1/internal/**",
                        "/api/payment/v1/alipay/notify",
                        "/api/payment/v1/alipay/return");
    }
}
