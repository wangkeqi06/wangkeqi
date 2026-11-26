package com.qilin.gateway.filter;

import io.netty.channel.ConnectTimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.ConnectException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeoutException;

/**
 * Keeps gateway failures in the same JSON envelope used by business services.
 */
@Component
@Order(-2)
public class GatewayErrorHandler implements ErrorWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GatewayErrorHandler.class);

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable error) {
        ServerHttpResponse response = exchange.getResponse();
        if (response.isCommitted()) {
            return Mono.error(error);
        }

        HttpStatus status = statusOf(error);
        String message = switch (status) {
            case SERVICE_UNAVAILABLE -> "下游服务暂不可用，请稍后重试";
            case GATEWAY_TIMEOUT -> "下游服务响应超时，请稍后重试";
            case NOT_FOUND -> "请求的资源不存在";
            default -> "系统繁忙，请稍后再试";
        };
        String code = status == HttpStatus.NOT_FOUND
                ? "404" : String.valueOf(status.value());
        log.error("gateway request failed path={}, status={}",
                exchange.getRequest().getPath().value(), status.value(), error);

        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] body = ("{\"code\":" + code + ",\"msg\":\"" + message + "\",\"data\":null}")
                .getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }

    private HttpStatus statusOf(Throwable error) {
        Throwable current = error;
        for (int depth = 0; current != null && depth < 12; depth++) {
            if (current instanceof ResponseStatusException statusException) {
                HttpStatus resolved = HttpStatus.resolve(statusException.getStatusCode().value());
                if (resolved != null) {
                    return resolved;
                }
            }
            if (current.getClass().getSimpleName().contains("NoResourceFoundException")) {
                return HttpStatus.NOT_FOUND;
            }
            if (current instanceof TimeoutException
                    || current instanceof ConnectTimeoutException
                    || current.getClass().getName().contains("Timeout")) {
                return HttpStatus.GATEWAY_TIMEOUT;
            }
            if (current instanceof ConnectException
                    || current instanceof UnknownHostException
                    || current.getClass().getName().contains("ConnectException")) {
                return HttpStatus.SERVICE_UNAVAILABLE;
            }
            if (current.getCause() == current) {
                break;
            }
            current = current.getCause();
        }
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }
}
