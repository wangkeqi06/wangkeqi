package com.qilin.gateway.config;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpCookie;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * 浏览器使用 HttpOnly Cookie 保存登录令牌，网关在转发时补成内部 Authorization 头。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class GatewaySessionCookieFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        HttpCookie cookie = exchange.getRequest().getCookies().getFirst("qilin_token");
        if (cookie == null || cookie.getValue().isBlank()) {
            return chain.filter(exchange);
        }
        ServerWebExchange mutated = exchange.mutate()
                .request(request -> request.headers(headers -> {
                    headers.set(HttpHeaders.AUTHORIZATION, cookie.getValue());
                    headers.set("X-Qilin-Cookie-Auth", "1");
                }))
                .build();
        return chain.filter(mutated);
    }
}
