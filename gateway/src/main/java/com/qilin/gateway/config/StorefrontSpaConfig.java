package com.qilin.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RequestPredicate;
import org.springframework.web.reactive.function.server.ServerResponse;

import static org.springframework.web.reactive.function.server.RequestPredicates.GET;
import static org.springframework.web.reactive.function.server.RouterFunctions.route;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Vue uses history routing. The gateway serves index.html for frontend routes
 * while leaving API and static asset routes to their dedicated handlers.
 */
@Configuration
public class StorefrontSpaConfig {

    @Bean
    public RouterFunction<ServerResponse> storefrontRoutes() {
        RequestPredicate frontendRoute = request -> {
            String path = request.path();
            if (path.startsWith("/api/")
                    || path.startsWith("/assets/")
                    || path.startsWith("/actuator/")
                    || path.startsWith("/favicon.")) {
                return false;
            }
            // 带扩展名的请求一律当成静态文件，交给静态资源处理器。
            // 原来只排除了 /favicon.*，导致 public/ 下的 qilin-avatar.svg、
            // qilin-placeholder.svg 被这里当成 SPA 路由吞掉，返回的是 index.html
            // （Content-Type: text/html），浏览器里就变成裂图。
            return !hasFileExtension(path);
        };
        return route(GET("/**").and(frontendRoute),
                request -> ServerResponse.ok()
                        .contentType(MediaType.TEXT_HTML)
                        .bodyValue(indexResource()));
    }

    /** 末段带扩展名（如 a.svg、b.png）视为静态文件；纯路由（如 /product/1）返回 false。 */
    private boolean hasFileExtension(String path) {
        int slash = path.lastIndexOf('/');
        String last = slash >= 0 ? path.substring(slash + 1) : path;
        int dot = last.lastIndexOf('.');
        return dot > 0;
    }

    /**
     * 按“工作目录=项目根 → 工作目录=gateway 模块目录 → jar 内 classpath”顺序找 index.html，
     * 这样 IDEA 里直接 Run GatewayApp 和命令行 java -jar 都能正确托管前端。
     */
    private Resource indexResource() {
        String userDir = System.getProperty("user.dir");
        Path[] candidates = {
                Path.of(userDir, "frontend", "dist", "index.html"),
                Path.of(userDir, "..", "frontend", "dist", "index.html")
        };
        for (Path candidate : candidates) {
            if (Files.isRegularFile(candidate)) {
                return new FileSystemResource(candidate.normalize());
            }
        }
        return new ClassPathResource("static/index.html");
    }
}
