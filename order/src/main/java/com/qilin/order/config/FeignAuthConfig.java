package com.qilin.order.config;

import cn.hutool.core.util.StrUtil;
import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Feign 调用时把当前请求的 Authorization 头带过去
 *
 * 订单服务调 user 服务的地址接口是要登录的，不带 token 会被拦截成"未登录"。
 */
@Configuration
public class FeignAuthConfig {

    private static final String TOKEN_HEADER = "Authorization";

    @Bean
    public RequestInterceptor authRequestInterceptor() {
        return template -> {
            ServletRequestAttributes attributes =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attributes == null) {
                return;
            }
            String token = attributes.getRequest().getHeader(TOKEN_HEADER);
            if (StrUtil.isNotBlank(token)) {
                template.header(TOKEN_HEADER, token);
            }
        };
    }
}
