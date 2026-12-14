package com.qilin.common.interceptors;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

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
        return !isInternalPath(request);
    }

    /**
     * 判断是不是内部接口。
     *
     * 这里千万不能用 {@code getRequestURI().contains("/internal/")} 直接比：
     * Tomcat 的 {@code getRequestURI()} 保留百分号编码，而 Spring MVC 是按**解码后**的路径
     * 去匹配 controller 的。于是 {@code /api/order/v1/%69nternal/ai/orders} 会先通过这段
     * "不是内部接口"的判断跳过令牌校验，再被 MVC 当成 {@code /internal/} 正常执行——
     * 内部接口等于完全裸奔。
     *
     * 修法：先把路径反复解码（最多 3 层，防双重编码），再判断。解不出来的一律当成内部接口，
     * 宁可误拦也不能放过。
     */
    private boolean isInternalPath(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path == null) {
            return false;
        }
        for (int i = 0; i < 3; i++) {
            String next;
            try {
                next = URLDecoder.decode(path, StandardCharsets.UTF_8);
            } catch (IllegalArgumentException e) {
                // 非法转义（如 %、%zz）：无法归一化，按内部接口处理，强制要求令牌
                return true;
            }
            if (next.equals(path)) {
                break;
            }
            path = next;
        }
        String normalized = path.replace('\\', '/').toLowerCase(Locale.ROOT);
        return normalized.contains("/internal/") || normalized.endsWith("/internal");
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
