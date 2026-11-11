package com.qilin.common.web;

import com.qilin.common.interceptors.InternalTokenFilter;
import com.qilin.common.interceptors.TraceIdFilter;
import feign.RequestInterceptor;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;

/**
 * 所有 Servlet 服务共用的 Web 基础设施。
 *
 * 用 Spring Boot 自动配置保证每个服务都装上 traceId 和内部接口鉴权过滤器。
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class CommonWebAutoConfiguration {

    @Value("${qilin.internal.token}")
    private String internalToken;

    /** 最先执行：把 traceId 放进 MDC。 */
    @Bean
    public FilterRegistrationBean<TraceIdFilter> traceIdFilterRegistration() {
        FilterRegistrationBean<TraceIdFilter> registration =
                new FilterRegistrationBean<>(new TraceIdFilter());
        registration.addUrlPatterns("/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }

    /** 内部接口统一鉴权：缺失或错误的 X-Internal-Token 一律 403。 */
    @Bean
    public FilterRegistrationBean<InternalTokenFilter> internalTokenFilterRegistration() {
        FilterRegistrationBean<InternalTokenFilter> registration =
                new FilterRegistrationBean<>(new InternalTokenFilter(internalToken));
        registration.addUrlPatterns("/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
        return registration;
    }

    /** Feign 出口带上当前请求的 traceId，保证跨服务调用仍是一条链路。 */
    @Bean
    public RequestInterceptor traceIdFeignInterceptor() {
        return template -> {
            String traceId = MDC.get(TraceIdFilter.TRACE_ID);
            if (traceId != null && !traceId.isBlank()) {
                template.header(TraceIdFilter.TRACE_HEADER, traceId);
            }
        };
    }

    @Bean
    public ServiceExceptionAdvice serviceExceptionAdvice() {
        return new ServiceExceptionAdvice();
    }
}
