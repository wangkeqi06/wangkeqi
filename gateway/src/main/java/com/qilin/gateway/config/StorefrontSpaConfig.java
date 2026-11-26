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
            return !path.startsWith("/api/")
                    && !path.startsWith("/assets/")
                    && !path.startsWith("/actuator/")
                    && !path.startsWith("/favicon.");
        };
        return route(GET("/**").and(frontendRoute),
                request -> ServerResponse.ok()
                        .contentType(MediaType.TEXT_HTML)
                        .bodyValue(indexResource()));
    }

    private Resource indexResource() {
        Path local = Path.of(System.getProperty("user.dir"), "frontend", "dist", "index.html");
        return Files.isRegularFile(local)
                ? new FileSystemResource(local)
                : new ClassPathResource("static/index.html");
    }
}
