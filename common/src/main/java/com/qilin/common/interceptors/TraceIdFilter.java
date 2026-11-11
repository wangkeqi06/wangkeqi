package com.qilin.common.interceptors;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * 把网关注入的 X-Trace-Id 放进 MDC，让日志 pattern 里的 %X{traceId} 真正有值。
 * Feign 出口再由 TraceIdFeignConfig 从 MDC 取同一个值继续往下游传。
 */
public class TraceIdFilter extends OncePerRequestFilter {

    public static final String TRACE_ID = "traceId";
    public static final String TRACE_HEADER = "X-Trace-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String traceId = request.getHeader(TRACE_HEADER);
        if (!isSafe(traceId)) {
            traceId = UUID.randomUUID().toString().replace("-", "");
        }
        MDC.put(TRACE_ID, traceId);
        response.setHeader(TRACE_HEADER, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(TRACE_ID);
        }
    }

    /**
     * 只接受短横线/下划线/字母数字，防止把换行等字符带进日志造成日志注入。
     */
    private boolean isSafe(String value) {
        return value != null && !value.isBlank() && value.length() <= 64
                && value.matches("[A-Za-z0-9_-]+");
    }
}
