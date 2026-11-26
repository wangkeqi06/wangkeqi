package com.qilin.gateway.filter;

import com.qilin.gateway.config.JwtVerifier;
import io.jsonwebtoken.Claims;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 网关统一鉴权过滤器
 *
 * 请求进来先过这里：
 *   1. 静态资源、白名单接口 -> 直接放行
 *   2. 其它接口 -> 必须带合法 token，否则返回 401
 *   3. 合法 -> 把 userId / role 放进请求头，转发给下游服务
 *
 * 为什么要在网关鉴权，下游服务不是也有拦截器吗？
 * 这叫"纵深防御"：
 *   - 网关挡掉绝大部分非法流量，下游服务不用每个请求都解析 token；
 *   - 万一网关配置漏了某条路由，下游的拦截器仍然能兜住。
 * 生产上网关还负责限流、熔断、灰度，这些都在这一层做。
 */
@Component
public class JwtAuthFilter implements GlobalFilter, Ordered {

    /** 完全不校验的路径前缀 */
    private static final List<String> WHITE_PREFIXES = List.of(
            "/assets/",
            "/actuator/metrics",
            "/api/order/v1/pay/notify"
    );

    /** 完全不校验的具体路径 */
    private static final List<String> WHITE_EXACT = List.of(
            "/", "/index.html", "/login.html", "/register.html",
            "/product.html", "/cart.html", "/checkout.html", "/orders.html",
            "/order.html", "/pay.html", "/mine.html", "/admin.html",
            "/favicon.ico",
            "/actuator",
            "/actuator/health",
            "/actuator/health/liveness",
            "/actuator/health/readiness",
            "/actuator/info",
            "/api/user/v1/login",
            "/api/user/v1/register",
            "/api/user/v1/email-code",
            "/api/user/v1/captcha",
            "/api/user/v1/password/reset",
            "/api/payment/v1/alipay/notify",
            "/api/payment/v1/alipay/return"
    );

    private final JwtVerifier jwtVerifier;

    public JwtAuthFilter(JwtVerifier jwtVerifier) {
        this.jwtVerifier = jwtVerifier;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        String method = exchange.getRequest().getMethod().name();

        // 0. 内部接口绝对不对外：哪怕带了 token 也不许从网关进来
        if (path.contains("/internal/")) {
            return reject(exchange, HttpStatus.FORBIDDEN, 403, "禁止访问");
        }

        // 1. 静态资源 / 白名单
        if (isWhitelisted(path, method)) {
            return chain.filter(exchange);
        }

        // 2. 取 token 并校验
        String token = exchange.getRequest().getHeaders().getFirst("Authorization");
        Claims claims = jwtVerifier.parse(token);
        if (claims == null) {
            return reject(exchange, HttpStatus.UNAUTHORIZED, 250006, "未登录，请先登录");
        }

        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove("X-User-Id");
                    headers.remove("X-User-Name");
                    headers.remove("X-User-Role");
                    Object id = claims.get("id");
                    Object name = claims.get("name");
                    Object role = claims.get("role");
                    if (id != null) {
                        headers.set("X-User-Id", String.valueOf(id));
                    }
                    if (name != null) {
                        headers.set("X-User-Name", String.valueOf(name));
                    }
                    headers.set("X-User-Role", role == null ? "0" : String.valueOf(role));
                })
                .build();
        return chain.filter(exchange.mutate().request(request).build());
    }

    /** 游客可访问的商品接口（只放行这三个"浏览类"GET，后台的 /page 不放） */
    private static final List<String> PUBLIC_GET_PATHS = List.of(
            "/api/product/v1/list",
            "/api/product/v1/detail/",
            "/api/product/v1/category/tree",
            "/api/product/v1/reviews",
            "/api/product/v1/brands",
            "/api/coupon/v1/center",
            "/api/seckill/v1/activities",
            "/api/ai/v1/service-info"
    );

    /**
     * 白名单判断
     *
     * 注意商品接口：**只有浏览类 GET** 才放行，写操作和后台分页都要登录，
     * 而且下游还有 @AdminOnly 做二次校验（纵深防御）。
     */
    private boolean isWhitelisted(String path, String method) {
        if (WHITE_EXACT.contains(path)) {
            return true;
        }
        if (path.endsWith(".html") || path.endsWith(".css") || path.endsWith(".js")
                || path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".svg")
                || path.endsWith(".webp")
                || path.endsWith(".ico")) {
            return true;
        }
        for (String prefix : WHITE_PREFIXES) {
            if (path.startsWith(prefix)) {
                return true;
            }
        }
        // 商品浏览：只放行"列表/详情/分类树"这三个 GET；
        // 后台分页 /page、购物车、增删改都必须登录
        if (HttpMethod.GET.name().equals(method)) {
            if (!path.startsWith("/api/")) {
                return true;
            }
            for (String publicPath : PUBLIC_GET_PATHS) {
                if (path.startsWith(publicPath)) {
                    return true;
                }
            }
        }
        // 其它一律需要登录
        return false;
    }

    private Mono<Void> reject(ServerWebExchange exchange, HttpStatus status, int code, String msg) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"code\":" + code + ",\"msg\":\"" + msg + "\",\"data\":null}";
        DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        // 数字越小越先执行；放在路由转发之前
        return -100;
    }
}
