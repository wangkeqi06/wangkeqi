package com.qilin.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.util.Arrays;

/**
 * 跨域（CORS）配置
 *
 * 虽然前端和网关同源（都由网关托管），正常不会跨域；
 * 但开发时经常直接用 file:// 打开 html 或者用 VSCode Live Server（端口不同），
 * 这时浏览器会发跨域请求，没有这段配置就会报 "blocked by CORS policy"。
 */
@Configuration
public class CorsConfig {

    @Value("${qilin.cors.allowed-origins:http://localhost:8080,http://127.0.0.1:8080}")
    private String allowedOrigins;

    @Bean
    public CorsWebFilter corsWebFilter() {
        CorsConfiguration config = new CorsConfiguration();
        Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .forEach(origin -> {
                    if (origin.contains("*")) {
                        config.addAllowedOriginPattern(origin);
                    } else {
                        config.addAllowedOrigin(origin);
                    }
                });
        if (config.getAllowedOrigins().isEmpty() && config.getAllowedOriginPatterns().isEmpty()) {
            throw new IllegalStateException("qilin.cors.allowed-origins must not be empty");
        }

        config.addAllowedHeader("Authorization");
        config.addAllowedHeader("Content-Type");
        config.addAllowedHeader("Accept");
        config.addAllowedHeader("Origin");
        config.addAllowedHeader("X-Requested-With");
        config.addAllowedMethod("GET");
        config.addAllowedMethod("POST");
        config.addAllowedMethod("PUT");
        config.addAllowedMethod("DELETE");
        config.addAllowedMethod("OPTIONS");
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return new CorsWebFilter(source);
    }
}
