package com.qilin.product.config;

import com.qilin.common.interceptors.LoginInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 购物车的登录拦截
 *
 * 商品服务整体不加载 common 的 InterceptorConfig（否则商品浏览也要登录），
 * 这里只给购物车这组接口挂登录拦截器：
 * 校验通过后 LoginInterceptor 会把当前用户放进 LoginUserHolder
 */
@Configuration
public class CartInterceptorConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new LoginInterceptor())
                .addPathPatterns(
                        "/api/product/v1/cart/**",
                        "/api/product/v1/favorites/**",
                        "/api/product/v1/history/**",
                        "/api/product/v1/reviews/create");
    }
}
