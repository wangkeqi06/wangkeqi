package com.qilin.common.interceptors;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 所有 /internal/ 接口的统一入口校验。
 *
 * 以前是各 Controller 自己用 @RequestHeader("X-Internal-Token") 取 token，
 * 少带这个头时 Spring 直接抛 MissingRequestHeaderException，被全局兜底成了
 * 500「系统繁忙」。这里在进入 Spring MVC 之前就拦下来，统一返回 403，
 * 同时保留 Controller 里的二次校验，做纵深防御。
 */
public class InternalTokenFilter extends OncePerRequestFilter {

    private static final String HEADER = "X-Internal-Token";
    private static final String FORBIDDEN_BODY =
            "{\"code\":250010,\"msg\":\"没有权限\",\"data\":null}";

    private final String internalToken;

    public InternalTokenFilter(String internalToken) {
        this.internalToken = internalToken;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().contains("/internal/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = request.getHeader(HEADER);
        if (!constantTimeEquals(token, internalToken)) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(FORBIDDEN_BODY);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean constantTimeEquals(String provided, String expected) {
        if (provided == null || expected == null) {
            return false;
        }
        return MessageDigest.isEqual(
                provided.getBytes(StandardCharsets.UTF_8),
                expected.getBytes(StandardCharsets.UTF_8));
    }
}
