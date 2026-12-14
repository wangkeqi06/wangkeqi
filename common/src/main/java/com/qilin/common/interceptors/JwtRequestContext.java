package com.qilin.common.interceptors;

import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 一个请求内的 JWT 解析结果缓存。
 *
 * <p>问题：{@link LoginInterceptor} 和 {@link AdminInterceptor} 原本各自解析一次 token、
 * 各自查一次 Redis。同一个后台接口如果两个拦截器都挂上，一个请求就要做 4 次 HMAC 验签
 * 和最多 6 次 Redis 往返——完全是重复劳动。
 *
 * <p>做法：第一个跑到的拦截器解析完把 {@link Claims} 放进 request attribute，
 * 后面的直接复用。attribute 的生命周期就是这一个请求，不会串号，
 * 也不需要 ThreadLocal（ThreadLocal 只给业务层取用户信息用）。
 */
final class JwtRequestContext {

    private static final String ATTRIBUTE = "qilin.jwt.claims";

    private JwtRequestContext() {
    }

    /** 取当前请求已解析的 claims；没解析过返回 null。 */
    static Claims get(HttpServletRequest request) {
        Object value = request.getAttribute(ATTRIBUTE);
        return value instanceof Claims claims ? claims : null;
    }

    /** 缓存解析结果，供同一请求后续的拦截器复用。 */
    static void set(HttpServletRequest request, Claims claims) {
        request.setAttribute(ATTRIBUTE, claims);
    }
}
