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
 *
 * <p>关键点：**只有在请求没有显式 Authorization 头时才用 Cookie 兜底**。
 * 原来是无条件 {@code headers.set(AUTHORIZATION, cookie)}，会覆盖调用方自己带的
 * Authorization——同一个进程里先登录管理员、再登录普通用户，Cookie 变成后者后，
 * 后面所有"带 admin token"的请求其实都是以普通用户身份执行的（实测返回 250010），
 * 排查起来非常反直觉。脚本、E2E、API 调试都会踩这个坑。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class GatewaySessionCookieFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        // 已经显式带了令牌就用它，Cookie 只是浏览器直接跳转（如支付宝收银台）时的兜底
        if (exchange.getRequest().getHeaders().containsKey(HttpHeaders.AUTHORIZATION)) {
            return chain.filter(exchange);
        }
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
